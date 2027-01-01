package com.shizuku.nettvremote

/** An app installed on the box. [activity] is null when only the package name is known. */
data class TvApp(val packageName: String, val activity: String?, val label: String)

const val FIREFOX = "org.mozilla.firefox"

/** SmartTube's editions, best first. */
val SMARTTUBE_PACKAGES = listOf(
    "org.smarttube.stable",
    "org.smarttube.beta",
    "com.liskovsoft.smarttubetv.beta",
    "com.teamsmart.videomanager.tv",
)

/** SmartTube is made for a remote and has no ads, so it comes before YouTube's own apps. */
private val YOUTUBE_PACKAGES = SMARTTUBE_PACKAGES + listOf(
    "com.google.android.youtube.tv",
    "com.google.android.youtube",
)

fun List<TvApp>.findSmartTube(): TvApp? = findFirstOf(SMARTTUBE_PACKAGES)

/** The app the YouTube button opens. */
fun List<TvApp>.findYouTube(): TvApp? = findFirstOf(YOUTUBE_PACKAGES)
    ?: find { app ->
        val label = app.label.lowercase()
        ("youtube" in label || "smarttube" in label) && "music" !in label && "kids" !in label
    }

private fun List<TvApp>.findFirstOf(packages: List<String>): TvApp? =
    packages.firstNotNullOfOrNull { name -> find { it.packageName == name } }

/** The pinned apps in order. Until the user pins or unpins something: YouTube and Firefox. */
fun List<TvApp>.pinned(chosen: List<String>?): List<TvApp> =
    chosen?.mapNotNull { name -> find { it.packageName == name } }
        ?: listOfNotNull(findYouTube(), find { it.packageName == FIREFOX })
