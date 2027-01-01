package com.shizuku.nettvremote

import android.app.Application
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shizuku.nettvremote.input.InputQueue
import com.shizuku.nettvremote.input.TypingEdit
import com.shizuku.nettvremote.input.typingEdit
import com.shizuku.nettvremote.links.Target
import com.shizuku.nettvremote.links.TvLink
import com.shizuku.nettvremote.links.bestTarget
import com.shizuku.nettvremote.links.parseTvLink
import com.shizuku.nettvremote.links.urlFor
import com.shizuku.nettvremote.ui.KeyPresses
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Status {
    /** No address is known yet: the very first start of a build without one. */
    data object NoAddress : Status

    /** [again] is true when the connection was there before and is being restored. */
    data class Connecting(val again: Boolean) : Status

    /** The TV is showing "Allow USB debugging?". */
    data object WaitingForTv : Status
    data class Connected(val name: String) : Status
    data class Failed(val problem: Problem) : Status
}

enum class Tab { Remote, Touchpad, Apps, Search }

sealed interface Mouse {
    data object Off : Mouse
    data object Starting : Mouse
    data class Ready(val method: MouseMethod) : Mouse
    data object Unavailable : Mouse
}

/** An app being installed on the box. [progress] is null once it is copied and installing. */
data class Installing(val fileName: String, val progress: Float?)

/** The last search or link sent to the TV, to show what became of it. */
data class Sent(val link: TvLink, val target: Target, val state: State) {
    enum class State { Sending, Opened, Failed }
}

class RemoteViewModel(application: Application) : AndroidViewModel(application), KeyPresses {
    private val preferences = Preferences(application)
    private val network = HomeNetwork(application)
    private val connector = BoxConnector(application, network)

    private val _status = MutableStateFlow<Status>(
        if (preferences.address == null) Status.NoAddress else Status.Connecting(again = false),
    )
    val status: StateFlow<Status> = _status

    var address by mutableStateOf(preferences.address)
        private set

    var tab by mutableStateOf(Tab.Remote)

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    private fun say(message: String) {
        messageChannel.trySend(message)
    }

    override fun onCleared() {
        connector.abort()
        connected?.let { thread { it.connection.close() } }
    }

    // ---- Connection ----

    @Volatile
    private var connected: ConnectedBox? = null
    private var connectJob: Job? = null
    private var hideJob: Job? = null
    private var heartbeatJob: Job? = null
    private var visible = false
    private var wasConnected = false

    /** The app came to the front. */
    fun onShown() {
        visible = true
        hideJob?.cancel()
        val current = connected
        if (current == null) {
            if (connectJob?.isActive != true) connect()
        } else {
            // The connection may have died while the phone was asleep. This finds out.
            viewModelScope.launch(Dispatchers.IO) { pingOrClose(current) }
        }
    }

    /** The app went to the back: hang up soon, so that nothing stays open on the box. */
    fun onHidden() {
        visible = false
        hideJob = viewModelScope.launch {
            delay(HANG_UP_AFTER_MS)
            while (installing != null) delay(1_000)
            stopConnecting()
            hangUp()
            if (preferences.address != null) _status.value = Status.Connecting(again = wasConnected)
        }
    }

    /** Tries again right now, e.g. because the user asked. */
    fun retry() {
        if (connected == null && _status.value is Status.Failed) connect()
    }

    /** Pressing a button also tries again, unless that would only make things worse. */
    private fun retryUnlessPointless() {
        val problem = (_status.value as? Status.Failed)?.problem
        if (problem != Problem.NotAllowed && problem != Problem.NotAnswering) retry()
    }

    /** Uses and remembers another address for the box. */
    fun changeAddress(newAddress: String) {
        preferences.address = newAddress
        address = newAddress
        wasConnected = false
        connect()
    }

    fun stopWaiting() {
        stopConnecting()
        _status.value = Status.Failed(Problem.NotAllowed)
    }

    private fun connect() {
        val previous = connectJob
        stopConnecting()
        _status.value = Status.Connecting(again = wasConnected)
        connectJob = viewModelScope.launch {
            previous?.join()
            hangUp()
            keepConnecting()
        }
    }

    private fun stopConnecting() {
        connectJob?.cancel()
        // Cancelling alone can't interrupt a blocked network call; closing its socket does.
        connector.abort()
    }

    private suspend fun hangUp() {
        val old = connected ?: return
        connected = null
        withContext(Dispatchers.IO) { old.connection.close() }
    }

    private suspend fun keepConnecting() {
        var attempt = 0
        while (true) {
            val target = preferences.address
            if (target == null) {
                _status.value = Status.NoAddress
                return
            }
            _status.value = Status.Connecting(again = wasConnected)
            val problem = openConnection(target) ?: return
            _status.value = Status.Failed(problem)
            delay(pauseBeforeRetry(problem, attempt++) ?: return)
            if (!visible) return
        }
    }

    /**
     * Rarely enough not to bother a box that is struggling. Without permission it doesn't retry
     * at all, because every attempt puts the question on the TV again.
     */
    private fun pauseBeforeRetry(problem: Problem, attempt: Int): Long? = when (problem) {
        Problem.NotAllowed -> null
        Problem.NotAnswering -> 60_000
        else -> longArrayOf(3_000, 5_000, 10_000, 20_000, 30_000).let { it[attempt.coerceAtMost(it.lastIndex)] }
    }

    /** Returns the problem, or null when connected. */
    private suspend fun openConnection(target: String): Problem? {
        val scope = viewModelScope
        val result = withContext(Dispatchers.IO) {
            try {
                val box = connector.connect(target) {
                    scope.launch {
                        if (_status.value is Status.Connecting) _status.value = Status.WaitingForTv
                    }
                }
                Result.success(box)
            } catch (e: BoxProblemException) {
                Result.failure(e)
            }
        }
        val opened = result.getOrElse { return (it as BoxProblemException).problem }
        connected = opened
        opened.connection.onClosed = { scope.launch { onLost(opened) } }
        if (!opened.connection.isOpen) {
            connected = null
            return Problem.Other
        }
        wasConnected = true
        mouse = Mouse.Off
        _status.value = Status.Connected(opened.name.ifEmpty { "TV box" })
        if (!opened.box.isFast) say("Connected in basic mode: buttons may be slow and the touchpad only swipes.")
        keepAlive(opened)
        sendLateKey()
        refreshApps(force = false)
        return null
    }

    private fun onLost(lost: ConnectedBox) {
        if (connected !== lost) return
        connected = null
        heartbeatJob?.cancel()
        mouse = Mouse.Off
        input.clear()
        _status.value = Status.Connecting(again = true)
        if (visible) connect()
    }

    private fun keepAlive(target: ConnectedBox) {
        heartbeatJob?.cancel()
        heartbeatJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                delay(HEARTBEAT_MS)
                pingOrClose(target)
            }
        }
    }

    private fun pingOrClose(target: ConnectedBox) {
        try {
            target.box.ping()
        } catch (_: TvBoxException) {
            // It answered, which is all that matters here.
        } catch (_: IOException) {
            target.connection.close()
        }
    }

    /** Runs [action] on the box. If the connection turns out to be dead, connects and tries once more. */
    private suspend fun <T> onBox(action: (TvBox) -> T): T {
        val first = awaitBox()
        return withContext(Dispatchers.IO) {
            try {
                action(first.box)
            } catch (e: TvBoxException) {
                throw e
            } catch (_: IOException) {
                first.connection.close()
                null
            }
        } ?: run {
            val second = awaitBox(except = first)
            withContext(Dispatchers.IO) { action(second.box) }
        }
    }

    private suspend fun awaitBox(except: ConnectedBox? = null): ConnectedBox {
        connected?.takeIf { it !== except }?.let { return it }
        if (except == null) retryUnlessPointless()
        // The old connection is still "connected" for a moment after it broke.
        status.first { (it is Status.Connected && connected !== except) || it is Status.Failed || it is Status.NoAddress }
        return connected?.takeIf { it !== except } ?: throw NotConnectedException()
    }

    private class NotConnectedException : IOException()

    /** Runs [action] in the background and tells the user if it fails. Returns whether it worked. */
    private suspend fun tryOnBox(whenRefused: String, action: (TvBox) -> Unit): Boolean = try {
        onBox(action)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: TvBoxException) {
        say(whenRefused)
        false
    } catch (_: IOException) {
        say("Not sent: the TV box isn't connected.")
        false
    }

    // ---- Buttons and pointer ----

    private val input = InputQueue()
    private val inputWaiting = Channel<Unit>(Channel.CONFLATED)

    /** A key pressed while the connection was down, sent if it comes back quickly. */
    private var lateKey: Pair<InputQueue.Event.Key, Long>? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            for (signal in inputWaiting) sendWaitingInput()
        }
    }

    private suspend fun sendWaitingInput() {
        while (true) {
            val target = connected
            val events = input.drain()
            if (events.isEmpty()) return
            try {
                target?.box?.send(events) ?: throw NotConnectedException()
            } catch (_: TvBoxException) {
                // The box refused this one; there is nothing to repeat.
            } catch (_: IOException) {
                target?.connection?.close()
                val key = events.lastOrNull { it is InputQueue.Event.Key } as InputQueue.Event.Key?
                withContext(Dispatchers.Main) {
                    if (key != null) lateKey = key to System.nanoTime()
                    retryUnlessPointless()
                }
            }
        }
    }

    private fun sendLateKey() {
        val (key, time) = lateKey ?: return
        lateKey = null
        if (System.nanoTime() - time < LATE_KEY_NS) add(key)
    }

    private fun add(event: InputQueue.Event) {
        input.add(event)
        inputWaiting.trySend(Unit)
    }

    override fun press(key: TvKey) = add(InputQueue.Event.Key(key.code))

    fun longPress(key: TvKey) = add(InputQueue.Event.Key(key.code, long = true))

    /** Called again and again while a button is held down. */
    override fun repeat(key: TvKey) {
        input.addRepeat(InputQueue.Event.Key(key.code))
        inputWaiting.trySend(Unit)
    }

    /** [x] and [y] are how far the finger moved, in dp. */
    fun movePointer(x: Float, y: Float) {
        val speed = pointerSpeed * POINTER_GAIN
        add(InputQueue.Event.Move(x * speed, y * speed))
    }

    fun mouseButton(down: Boolean) = add(InputQueue.Event.Button(down))

    fun scroll(vertical: Int, horizontal: Int) = add(InputQueue.Event.Scroll(vertical, horizontal))

    var mouse by mutableStateOf<Mouse>(Mouse.Off)
        private set
    var padMode by mutableStateOf(preferences.padMode)
        private set
    var pointerSpeed by mutableStateOf(preferences.pointerSpeed)
        private set
    var mouseMethod by mutableStateOf(preferences.mouseMethod)
        private set

    fun choosePadMode(mode: PadMode) {
        padMode = mode
        preferences.padMode = mode
    }

    fun changePointerSpeed(speed: Float) {
        pointerSpeed = speed
        preferences.pointerSpeed = speed
    }

    fun chooseMouseMethod(method: MouseMethod?) {
        mouseMethod = method
        preferences.mouseMethod = method
        mouse = Mouse.Off
    }

    /** Called when the touchpad is on screen. The box gets a mouse only when it is needed. */
    fun startMouse() {
        val target = connected ?: return
        if (mouse == Mouse.Starting || mouse is Mouse.Ready) return
        mouse = Mouse.Starting
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { target.box.startMouse(mouseMethod) } }
            if (connected !== target) return@launch
            mouse = result.fold({ Mouse.Ready(it) }, { Mouse.Unavailable })
        }
    }

    fun retryMouse() {
        mouse = Mouse.Off
        startMouse()
    }

    // ---- Typing ----

    private sealed interface Typing {
        /** The phone's text field now holds [text]. */
        data class Text(val text: String) : Typing
        data class Whole(val text: String) : Typing
        data object Enter : Typing
        data object Backspace : Typing
        data object Forget : Typing
    }

    private val typing = Channel<Typing>(Channel.UNLIMITED)
    private var onTv = ""

    var liveTyping by mutableStateOf(preferences.liveTyping)
        private set

    init {
        viewModelScope.launch {
            var next: Typing? = null
            while (true) {
                var step = next ?: typing.receive()
                next = null
                // While the box was busy more letters may have come in. Only the last text counts.
                while (step is Typing.Text) {
                    val following = typing.tryReceive().getOrNull() ?: break
                    if (following is Typing.Text) step = following else { next = following; break }
                }
                type(step)
            }
        }
    }

    private suspend fun type(step: Typing) {
        when (step) {
            is Typing.Text -> if (send(typingEdit(onTv, step.text))) onTv = step.text
            is Typing.Whole -> send(TypingEdit(0, step.text))
            Typing.Enter -> {
                tap(TvKey.Enter)
                onTv = ""
            }
            Typing.Backspace -> tap(TvKey.Backspace)
            Typing.Forget -> onTv = ""
        }
    }

    /** In order with the text, unlike [press]. */
    private suspend fun tap(key: TvKey) {
        tryOnBox(whenRefused = "The TV didn't accept that.") { it.send(listOf(InputQueue.Event.Key(key.code))) }
    }

    private suspend fun send(edit: TypingEdit): Boolean = edit.isEmpty || tryOnBox(
        whenRefused = "The TV didn't accept these letters here. English works; for other languages use Search.",
    ) { it.edit(edit) }

    fun typeLive(text: String) {
        typing.trySend(Typing.Text(text))
    }

    fun typeWhole(text: String) {
        if (text.isNotEmpty()) typing.trySend(Typing.Whole(text))
    }

    fun typeEnter() {
        typing.trySend(Typing.Enter)
    }

    fun typeBackspace() {
        typing.trySend(Typing.Backspace)
    }

    /** The phone's text field was emptied without deleting anything on the TV. */
    fun startNewText() {
        typing.trySend(Typing.Forget)
    }

    fun chooseLiveTyping(live: Boolean) {
        liveTyping = live
        preferences.liveTyping = live
        startNewText()
    }

    // ---- Search and links ----

    /** What is in the search box. Kept here so a shared link can fill it in. */
    var draft by mutableStateOf("")
    var history by mutableStateOf(preferences.history)
        private set
    var sent by mutableStateOf<Sent?>(null)
        private set
    private var openJob: Job? = null

    /** The app that opens videos: normally SmartTube. */
    val videoApp: TvApp?
        get() = apps?.findYouTube()

    fun open(link: TvLink, target: Target) {
        val url = link.urlFor(target) ?: return
        remember(
            when (link) {
                is TvLink.Search -> link.query
                is TvLink.YouTube -> link.original
                is TvLink.Web -> link.url
                TvLink.Empty, TvLink.NotAllowed -> return
            },
        )
        val packageName = when (target) {
            Target.SmartTube -> videoApp?.packageName ?: SMARTTUBE_PACKAGES.first()
            Target.Firefox -> FIREFOX
        }
        openJob?.cancel()
        openJob = viewModelScope.launch {
            sent = Sent(link, target, Sent.State.Sending)
            val worked = tryOnBox(whenRefused = "${nameOf(target)} couldn't open this. Is it installed on the box?") {
                it.open(url, packageName)
            }
            sent = Sent(link, target, if (worked) Sent.State.Opened else Sent.State.Failed)
        }
    }

    fun nameOf(target: Target): String = when (target) {
        Target.SmartTube -> videoApp?.label ?: "SmartTube"
        Target.Firefox -> "Firefox"
    }

    /** Text shared from another app goes straight to the TV, and stays visible to send elsewhere. */
    fun openShared(text: String) {
        val link = parseTvLink(text)
        draft = when (link) {
            is TvLink.Search -> link.query
            is TvLink.YouTube -> link.original
            is TvLink.Web -> link.url
            TvLink.Empty, TvLink.NotAllowed -> ""
        }
        tab = Tab.Search
        if (draft.isEmpty()) say("Only web links and text can be sent to the TV.") else open(link, link.bestTarget)
    }

    private fun remember(text: String) {
        history = (listOf(text) + history.filter { it != text }).take(HISTORY_SIZE)
        preferences.history = history
    }

    fun clearHistory() {
        history = emptyList()
        preferences.history = history
    }

    // ---- Apps ----

    /** Null only until the box has answered for the very first time. */
    var apps by mutableStateOf(preferences.apps)
        private set
    val icons = mutableStateMapOf<String, ImageBitmap>()
    private var pins by mutableStateOf(preferences.pins)
    private var appsJob: Job? = null
    private val iconFolder = File(application.cacheDir, "icons")

    var opening by mutableStateOf<String?>(null)
        private set

    val pinned: List<TvApp>
        get() = apps.orEmpty().pinned(pins)

    init {
        viewModelScope.launch { for (app in apps.orEmpty()) loadIcon(app, fromBox = null) }
    }

    fun togglePin(app: TvApp) {
        val current = pinned.map { it.packageName }
        val unpin = app.packageName in current
        pins = if (unpin) current - app.packageName else current + app.packageName
        preferences.pins = pins
        say(if (unpin) "${app.label} unpinned" else "${app.label} pinned")
    }

    fun launch(app: TvApp) {
        viewModelScope.launch {
            opening = app.packageName
            tryOnBox(whenRefused = "${app.label} couldn't be opened.") { it.launch(app) }
            if (opening == app.packageName) opening = null
        }
    }

    fun openTvSettings() {
        viewModelScope.launch { tryOnBox(whenRefused = "The TV's settings couldn't be opened.") { it.openSettings() } }
    }

    fun refreshApps(force: Boolean = true) {
        val target = connected ?: return
        appsJob?.cancel()
        appsJob = viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { target.box.apps() } }.getOrElse {
                if (force || apps == null) say("Couldn't read the apps on the box.")
                if (apps == null) apps = emptyList()
                return@launch
            }
            if (list != apps) {
                apps = list
                preferences.apps = list
            }
            for (app in list) {
                if (force || app.packageName !in icons) loadIcon(app, fromBox = target.box)
            }
        }
    }

    /** Icons are kept on the phone, because reading them from the box takes a while. */
    private suspend fun loadIcon(app: TvApp, fromBox: TvBox?) {
        val icon = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(iconFolder, "${app.packageName}.png")
                if (fromBox != null) {
                    fromBox.icon(app)?.let {
                        iconFolder.mkdirs()
                        file.writeBytes(it)
                    }
                }
                BitmapFactory.decodeFile(file.path)
            }.getOrNull()
        }
        if (icon != null) icons[app.packageName] = icon.asImageBitmap()
    }

    // ---- Installing ----

    var installing by mutableStateOf<Installing?>(null)
        private set

    /** Installs an APK chosen on the phone. The remote keeps working meanwhile. */
    fun install(apk: Uri) {
        val target = connected?.box
        if (target == null) {
            say("Connect to the TV box first.")
            return
        }
        if (installing != null) return
        installing = Installing("app", 0f)
        viewModelScope.launch {
            val (name, size) = withContext(Dispatchers.IO) { describe(apk) }
            val problem = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = getApplication<Application>().contentResolver.openInputStream(apk)
                        ?: throw IOException("cannot open")
                    stream.use {
                        target.install(it) { copied ->
                            val progress = if (size > 0) copied.toFloat() / size else 0f
                            installing = Installing(name, progress.takeIf { it < 1f })
                        }
                    }
                }.exceptionOrNull()
            }
            installing = null
            say(
                when (problem) {
                    null -> "$name is installed on the box."
                    is TvBoxException -> problem.message.orEmpty()
                    else -> "Couldn't copy $name to the box. Try again."
                },
            )
            if (problem == null) refreshApps(force = false)
        }
    }

    private fun describe(file: Uri): Pair<String, Long> {
        var name = "app"
        var size = 0L
        runCatching {
            getApplication<Application>().contentResolver.query(file, null, null, null, null)?.use { row ->
                if (row.moveToFirst()) {
                    val nameColumn = row.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeColumn = row.getColumnIndex(OpenableColumns.SIZE)
                    if (nameColumn >= 0) name = row.getString(nameColumn) ?: name
                    if (sizeColumn >= 0) size = row.getLong(sizeColumn)
                }
            }
        }
        return name to size
    }

    // ---- Finding the box ----

    /** Null until the user has searched. */
    var foundBoxes by mutableStateOf<List<String>?>(null)
        private set
    var isSearching by mutableStateOf(false)
        private set

    fun search() {
        if (isSearching) return
        isSearching = true
        viewModelScope.launch {
            foundBoxes = runCatching { network.findBoxes() }.getOrDefault(emptyList())
            isSearching = false
        }
    }

    private companion object {
        const val HANG_UP_AFTER_MS = 20_000L
        const val HEARTBEAT_MS = 20_000L
        const val LATE_KEY_NS = 8_000_000_000L
        const val POINTER_GAIN = 1.5f
        const val HISTORY_SIZE = 20
    }
}
