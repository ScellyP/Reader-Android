package com.scell.novelreader.redesign.data

/** What AppUpdater reports (the JSON it sends the page): see assets/app-update.js. */
data class UpdateState(
    val status: String = "", val step: String = "", val current: String = "", val version: String = "",
    val percent: Double = 0.0, val message: String = "", val manual: Boolean = false,
)

/** What the update bar shows. [actionCall] is the AppUpdater action to run: downloadUpdate, installUpdate or checkForUpdate. */
data class UpdateBar(
    val show: Boolean, val text: String, val progress: Int?, val actionLabel: String?, val actionCall: String?,
    val dot: Boolean, val autoHide: Boolean,
)

/** plan() from assets/app-update.js. */
object UpdatePlan {
    private val QUIET = UpdateBar(false, "", null, null, null, dot = false, autoHide = false)

    fun plan(s: UpdateState): UpdateBar {
        val version = s.version
        return when (s.status) {
            "checking" -> if (s.manual) UpdateBar(true, "Checking for updates\u2026", null, null, null, false, false) else QUIET
            "uptodate" -> if (s.manual) UpdateBar(true, "You're up to date" + (if (s.current.isNotEmpty()) " (${s.current})" else ""), null, null, null, false, true) else QUIET
            "available" -> UpdateBar(true, "Update $version available", null, "Download", "downloadUpdate", true, false)
            "downloading" -> {
                val pct = Math.max(0, Math.min(100, Math.floor(s.percent + 0.5).toInt()))
                UpdateBar(true, "Downloading $version\u2026 $pct%", pct, null, null, true, false)
            }
            "ready" -> UpdateBar(true, s.message.ifEmpty { "Update $version is ready to install" }, null, "Install", "installUpdate", true, false)
            "needpermission" -> UpdateBar(true, s.message.ifEmpty { "Allow installing apps from Novel Reader, then come back." }, null, "Open settings", "installUpdate", true, false)
            "installing" -> UpdateBar(true, "Installing\u2026", null, null, null, true, false)
            "failed" -> {
                if (s.step == "check" && !s.manual) QUIET
                else {
                    val retry = when (s.step) { "download" -> "downloadUpdate"; "install" -> "installUpdate"; else -> "checkForUpdate" }
                    UpdateBar(true, s.message.ifEmpty { "The update failed." }, null, "Try again", retry, false, false)
                }
            }
            else -> QUIET
        }
    }
}
