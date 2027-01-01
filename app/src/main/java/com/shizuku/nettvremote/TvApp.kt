package com.shizuku.nettvremote

/** An app installed on the box. [activity] is null when only the package name is known. */
data class TvApp(val packageName: String, val activity: String?, val label: String)

private val YOUTUBE_PACKAGES = listOf(
    "com.google.android.youtube.tv",
    "com.google.android.youtube",
    "org.smarttube.stable",
    "org.smarttube.beta",
    "com.liskovsoft.smarttubetv.beta",
    "com.teamsmart.videomanager.tv",
)

/** The app the YouTube button opens: YouTube itself, or a replacement such as SmartTube. */
fun List<TvApp>.findYouTube(): TvApp? =
    YOUTUBE_PACKAGES.firstNotNullOfOrNull { name -> find { it.packageName == name } }
        ?: find { app ->
            val label = app.label.lowercase()
            ("youtube" in label || "smarttube" in label) && "music" !in label && "kids" !in label
        }

/** WorldLink's NETTV app, on boxes where it is a separate app rather than the home screen. */
fun List<TvApp>.findNettv(): TvApp? = find { it.packageName == "np.com.androidtv.nettv" }
