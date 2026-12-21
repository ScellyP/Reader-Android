package com.scell.novelreader.redesign.data

/** A "Fetch new chapters" / "Delete chapters" job as ChapterTools reports it. */
data class JobInfo(
    val id: String = "",
    val kind: String = "fetch",       // "fetch" or "delete"
    val status: String = "running",   // starting | waiting | running | done | failed
    val novel: String = "",
    val count: Int = 0,
    val message: String = "",
    val latest: String = "",
) {
    val running: Boolean get() = status == "starting" || status == "waiting" || status == "running"
}

/** What the progress window says. [phase] is "running", "done" or "failed"; [button] is "Hide" while running, then "Close". */
data class JobText(val title: String, val phase: String, val status: String, val latest: String, val message: String, val button: String)

/** describeJob / elapsedText / chaptersWord from assets/reader.js. */
object JobTextBuilder {
    fun chaptersWord(n: Int) = if (n == 1) "1 chapter" else "$n chapters"

    fun elapsedText(ms: Long): String {
        val sec = Math.max(0L, ms / 1000)
        return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
    }

    fun describe(j: JobInfo, elapsedMs: Long): JobText {
        val fetching = j.kind != "delete"
        val verbPast = if (fetching) "downloaded" else "deleted"
        var phase = "running"; var status = ""; var latest = ""; var message = ""; var button = "Hide"
        val title = if (fetching) "Fetching new chapters" else "Deleting chapters"
        if (j.status == "done" || j.status == "failed") {
            phase = j.status
            status = if (j.status == "failed") "Something went wrong"
            else if (j.count > 0) chaptersWord(j.count) + " " + verbPast
            else if (fetching) "You're up to date" else "Nothing to delete"
            latest = if (fetching && j.count > 0 && j.latest.isNotEmpty()) "Newest: " + j.latest else ""
            return JobText(title, phase, status, latest, j.message, "Close")
        }
        if (j.status == "waiting") {
            status = "Waiting for permission\u2026"; message = j.message
        } else if (j.status == "starting") {
            status = "Starting\u2026"
        } else if (j.count > 0) {
            status = chaptersWord(j.count) + " " + verbPast + " so far"
            latest = if (fetching && j.latest.isNotEmpty()) "Latest: " + j.latest else ""
        } else {
            status = if (fetching) "Looking for new chapters\u2026" else "Deleting\u2026"
        }
        if (j.status == "running" && elapsedMs > 0) message = "Running for " + elapsedText(elapsedMs) + ". You can hide this; it carries on in the background."
        return JobText(title, phase, status, latest, message, button)
    }
}
