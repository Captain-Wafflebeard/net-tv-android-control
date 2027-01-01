package com.shizuku.nettvremote

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class PadMode { Pointer, Swipe }

/** Everything the app remembers, in its private storage on this phone. */
class Preferences(context: Context) {
    private val store = context.getSharedPreferences("remote", Context.MODE_PRIVATE)

    /** The address entered in the app wins over the one built in. */
    var address: String?
        get() = store.getString("address", null) ?: BuildConfig.BOX_IP.ifEmpty { null }
        set(value) = store.edit().putString("address", value).apply()

    /** Package names in order, or null while the user hasn't changed the pins. */
    var pins: List<String>?
        get() = store.getString("pins", null)?.let(::readList)
        set(value) = store.edit().putString("pins", value?.let { JSONArray(it).toString() }).apply()

    var history: List<String>
        get() = store.getString("history", null)?.let(::readList).orEmpty()
        set(value) = store.edit().putString("history", JSONArray(value).toString()).apply()

    var pointerSpeed: Float
        get() = store.getFloat("pointerSpeed", 1f)
        set(value) = store.edit().putFloat("pointerSpeed", value).apply()

    var padMode: PadMode
        get() = PadMode.entries.find { it.name == store.getString("padMode", null) } ?: PadMode.Pointer
        set(value) = store.edit().putString("padMode", value.name).apply()

    /** Null = use the first method that works. */
    var mouseMethod: MouseMethod?
        get() = MouseMethod.entries.find { it.name == store.getString("mouseMethod", null) }
        set(value) = store.edit().putString("mouseMethod", value?.name).apply()

    var liveTyping: Boolean
        get() = store.getBoolean("liveTyping", true)
        set(value) = store.edit().putBoolean("liveTyping", value).apply()

    /** The box's apps as last seen, so they are on screen before the box has answered. */
    var apps: List<TvApp>?
        get() = store.getString("apps", null)?.let { text ->
            runCatching {
                val array = JSONArray(text)
                List(array.length()) { i ->
                    val app = array.getJSONObject(i)
                    TvApp(app.getString("package"), app.optString("activity").ifEmpty { null }, app.getString("label"))
                }
            }.getOrNull()
        }
        set(value) {
            val array = JSONArray()
            value.orEmpty().forEach {
                array.put(JSONObject().put("package", it.packageName).put("activity", it.activity.orEmpty()).put("label", it.label))
            }
            store.edit().putString("apps", array.toString()).apply()
        }

    private fun readList(text: String): List<String>? = runCatching {
        val array = JSONArray(text)
        List(array.length()) { array.getString(it) }
    }.getOrNull()
}
