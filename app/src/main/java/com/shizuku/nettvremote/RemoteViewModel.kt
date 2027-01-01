package com.shizuku.nettvremote

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shizuku.nettvremote.adb.AdbConnection
import com.shizuku.nettvremote.adb.AdbKey
import com.shizuku.nettvremote.adb.AdbNotAllowedException
import java.io.File
import java.io.IOException
import java.net.Socket
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Status {
    data class Disconnected(val problem: String? = null) : Status
    data class Connecting(val address: String) : Status

    /** The TV is showing "Allow USB debugging?". */
    data class WaitingForTv(val address: String) : Status
    data class Connected(val address: String, val name: String) : Status
}

/** An app being installed on the box. [progress] is null once it is copied and installing. */
data class Installing(val fileName: String, val progress: Float?)

class RemoteViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = application.getSharedPreferences("remote", Context.MODE_PRIVATE)
    private val network = HomeNetwork(application)

    var status by mutableStateOf<Status>(Status.Disconnected())
        private set
    var savedAddress by mutableStateOf(
        preferences.getString("address", null) ?: BuildConfig.BOX_IP.ifEmpty { null },
    )
        private set

    /** Null until the first search has finished. */
    var foundBoxes by mutableStateOf<List<String>?>(null)
        private set
    var isSearching by mutableStateOf(false)
        private set

    /** Null while the list is still being read from the box. */
    var apps by mutableStateOf<List<TvApp>?>(null)
        private set
    val icons = mutableStateMapOf<String, ImageBitmap>()

    var installing by mutableStateOf<Installing?>(null)
        private set

    /** True while asking what to do about YouTube not being on the box. */
    var youTubeMissing by mutableStateOf(false)
        private set

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    private var box: TvBox? = null
    private var connectJob: Job? = null
    private var appsJob: Job? = null

    @Volatile
    private var pendingSocket: Socket? = null

    // Small on purpose: if the box falls behind, extra presses are dropped instead of piling up
    // and moving the selection long after the button was let go.
    private val actions = Channel<(TvBox) -> Unit>(capacity = 8)

    init {
        viewModelScope.launch {
            for (action in actions) perform(action)
        }
    }

    // ---- Connecting ----

    /** Called whenever the app comes to the front. */
    fun onAppVisible() {
        val address = savedAddress
        when (status) {
            is Status.Connected -> actions.trySend { it.ping() } // reconnects if this fails
            is Status.Disconnected -> if (address != null) connect(address) else search()
            else -> Unit
        }
    }

    fun search() {
        if (isSearching) return
        isSearching = true
        viewModelScope.launch {
            foundBoxes = runCatching { network.findBoxes() }.getOrDefault(emptyList())
            isSearching = false
        }
    }

    fun connect(address: String) {
        abortConnecting()
        connectJob = viewModelScope.launch { openConnection(address) }
    }

    private fun abortConnecting() {
        connectJob?.cancel()
        // Cancelling alone can't interrupt a blocked network call; closing its socket does.
        val socket = pendingSocket ?: return
        pendingSocket = null
        thread { runCatching { socket.close() } }
    }

    fun cancelConnecting() {
        abortConnecting()
        status = Status.Disconnected()
        search()
    }

    fun disconnect() {
        abortConnecting()
        dropConnection()
        apps = null
        savedAddress = null
        preferences.edit().remove("address").apply()
        status = Status.Disconnected()
        search()
    }

    private suspend fun openConnection(address: String) {
        dropConnection()
        status = Status.Connecting(address)
        val scope = viewModelScope
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val context = getApplication<Application>()
                val connection = AdbConnection.connect(
                    host = address.substringBefore(':'),
                    port = address.substringAfter(':', "").toIntOrNull() ?: AdbConnection.DEFAULT_PORT,
                    key = AdbKey.loadOrCreate(File(context.filesDir, "adbkey")),
                    keyName = "nettv-remote@${Build.MODEL.replace(Regex("[^A-Za-z0-9_.-]"), "-")}",
                    socketFactory = network.socketFactory(),
                    onSocket = { pendingSocket = it },
                    onWaitingForApproval = {
                        scope.launch {
                            if (status is Status.Connecting) status = Status.WaitingForTv(address)
                        }
                    },
                )
                try {
                    val helper = context.assets.open("helper.jar").use { it.readBytes() }
                    val name = connection.shell("getprop ro.product.model").trim()
                    val tvBox = TvBox(connection, helper)
                    // Cancelled while connecting: nobody is left to use this connection.
                    if (!isActive) throw IOException("cancelled")
                    tvBox to name
                } catch (e: Exception) {
                    connection.close()
                    throw e
                }
            }
        }
        pendingSocket = null
        val (tvBox, name) = result.getOrElse { problem ->
            status = Status.Disconnected(describe(problem, address))
            if (foundBoxes == null) search()
            return
        }
        box = tvBox
        savedAddress = address
        preferences.edit().putString("address", address).apply()
        status = Status.Connected(address, name.ifEmpty { "TV box" })
        if (!tvBox.isFast) messageChannel.trySend("Connected in basic mode. Buttons may react slowly.")
        refreshApps()
    }

    private fun dropConnection() {
        appsJob?.cancel()
        val old = box ?: return
        box = null
        thread { old.close() }
    }

    private fun describe(problem: Throwable, address: String): String = when (problem) {
        is AdbNotAllowedException ->
            "${problem.message} Connect again, then press OK on the TV using the box's own remote."
        else ->
            "Can't reach $address. Check that the box is on, USB debugging is enabled, " +
                "and this phone is on the same Wi-Fi."
    }

    // ---- Remote control ----

    fun press(key: TvKey) {
        actions.trySend { it.press(key) }
    }

    fun type(text: String) {
        if (text.isEmpty()) return
        actions.trySend {
            try {
                it.type(text)
            } catch (_: TvBoxException) {
                throw TvBoxException("The TV can only receive English letters, numbers and symbols.")
            }
        }
    }

    fun launch(app: TvApp) {
        actions.trySend {
            try {
                it.launch(app)
            } catch (_: TvBoxException) {
                throw TvBoxException("${app.label} could not be opened.")
            }
        }
    }

    fun openYouTube() {
        val installed = apps
        val youTube = installed?.findYouTube()
        when {
            youTube != null -> launch(youTube)
            installed == null -> messageChannel.trySend("Still reading the app list from the box…")
            else -> youTubeMissing = true
        }
    }

    fun dismissYouTubeMissing() {
        youTubeMissing = false
    }

    fun openSettings() {
        actions.trySend {
            try {
                it.openSettings()
            } catch (_: TvBoxException) {
                throw TvBoxException("Settings could not be opened.")
            }
        }
    }

    private suspend fun perform(action: (TvBox) -> Unit) {
        val target = box ?: return
        val problem = attempt(target, action) ?: return
        if (problem is TvBoxException) {
            messageChannel.trySend(problem.message.orEmpty())
            return
        }
        // The connection dropped, e.g. the phone slept or the box restarted. Try once more,
        // unless the user has disconnected or picked another box in the meantime.
        val address = (status as? Status.Connected)?.address ?: return
        if (box !== target) return
        connect(address)
        connectJob?.join()
        box?.let { attempt(it, action) }
    }

    private suspend fun attempt(target: TvBox, action: (TvBox) -> Unit): Throwable? =
        withContext(Dispatchers.IO) { runCatching { action(target) }.exceptionOrNull() }

    // ---- Installed apps ----

    fun refreshApps() {
        val target = box ?: return
        appsJob?.cancel()
        appsJob = viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { target.apps() } }
            val list = loaded.getOrElse {
                apps = apps.orEmpty()
                messageChannel.trySend("Couldn't read the app list from the box.")
                return@launch
            }
            apps = list
            for (app in list) {
                if (app.packageName in icons) continue
                val icon = withContext(Dispatchers.IO) {
                    runCatching {
                        target.icon(app)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                    }.getOrNull()
                }
                if (icon != null) icons[app.packageName] = icon.asImageBitmap()
            }
        }
    }

    /** Installs an APK chosen on the phone. The remote keeps working meanwhile. */
    fun install(apk: Uri) {
        val target = box ?: return
        if (installing != null) return
        val resolver = getApplication<Application>().contentResolver
        installing = Installing("app", 0f)
        viewModelScope.launch {
            val problem = withContext(Dispatchers.IO) {
                runCatching {
                    var name = "app"
                    var size = 0L
                    resolver.query(apk, null, null, null, null)?.use { row ->
                        if (row.moveToFirst()) {
                            val nameColumn = row.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeColumn = row.getColumnIndex(OpenableColumns.SIZE)
                            if (nameColumn >= 0) name = row.getString(nameColumn) ?: name
                            if (sizeColumn >= 0) size = row.getLong(sizeColumn)
                        }
                    }
                    val stream = resolver.openInputStream(apk) ?: throw IOException("cannot open")
                    stream.use {
                        target.install(it) { sent ->
                            val progress = if (size > 0) sent.toFloat() / size else 0f
                            installing = Installing(name, progress.takeIf { it < 1f })
                        }
                    }
                }.exceptionOrNull()
            }
            val name = installing?.fileName
            installing = null
            messageChannel.trySend(
                when (problem) {
                    null -> "Installed $name on the box."
                    is TvBoxException -> problem.message.orEmpty()
                    else -> "Couldn't copy $name to the box. Try again."
                },
            )
            if (problem == null) refreshApps()
        }
    }

    override fun onCleared() = dropConnection()
}
