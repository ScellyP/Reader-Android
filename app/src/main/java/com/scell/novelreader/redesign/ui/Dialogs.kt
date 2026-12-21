package com.scell.novelreader.redesign.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.scell.novelreader.redesign.data.DeletePreview
import com.scell.novelreader.redesign.data.JobInfo
import com.scell.novelreader.redesign.data.JobTextBuilder
import com.scell.novelreader.redesign.ui.components.Ico
import com.scell.novelreader.redesign.ui.components.Icon
import com.scell.novelreader.redesign.ui.theme.LocalReaderColors
import com.scell.novelreader.redesign.ui.theme.ReaderFonts
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** A round icon, a title and content in a card: the shape all the page's small dialogs share. */
@Composable
private fun DialogCard(icon: Icon, tint: androidx.compose.ui.graphics.Color? = null, content: @Composable () -> Unit) {
    val c = LocalReaderColors.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.panel).border(BorderStroke(1.dp, c.borderStrong), shape).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val t = tint ?: c.accent
        Box(Modifier.size(52.dp).clip(CircleShape).background(t.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Ico(icon, t, 24.dp) }
        content()
    }
}

/** "Delete chapters": the number of the last chapter to remove, with a live preview of what that reaches. */
@Composable
fun DeleteChaptersDialog(novel: String, chapterTitles: List<String>, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val c = LocalReaderColors.current
    var text by remember { mutableStateOf("") }
    val state = DeletePreview.describe(text, chapterTitles)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(60); try { focus.requestFocus() } catch (e: Exception) { /* the field is not on screen yet */ } }

    Dialog(onDismissRequest = onDismiss) {
        DialogCard(Icon.Trash, tint = c.danger) {
            Text("Delete chapters", color = c.text, fontFamily = ReaderFonts.newsreader, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text(
                "Removes the chapter files of \u201c$novel\u201d from chapter 1 up to the number you enter. This can\u2019t be undone.",
                color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
            )
            Text("Delete chapters 1 up to chapter number", color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
            val shape = RoundedCornerShape(10.dp)
            BasicTextField(
                value = text, onValueChange = { text = it.take(6) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = TextStyle(color = c.text, fontFamily = ReaderFonts.ui, fontSize = 18.sp),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().clip(shape).border(BorderStroke(1.dp, c.border), shape).padding(12.dp)) {
                        if (text.isEmpty()) Text("e.g. 120", color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 16.sp)
                        inner()
                    }
                },
            )
            Text(
                state.preview.ifEmpty { " " }, color = if (state.warn) c.danger else c.muted, fontFamily = ReaderFonts.ui,
                fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                DialogButton("Cancel", primary = false, onClick = onDismiss)
                DialogButton(state.buttonLabel, primary = true, enabled = state.canDelete, danger = true) { state.number?.let(onConfirm) }
            }
        }
    }
}

/**
 * The "Fetching new chapters" / "Deleting chapters" window. Hide closes it while the job carries on; tapping the
 * fetch row brings it back. It is not closed by tapping outside it (a stray tap should not hide the progress).
 */
@Composable
fun JobWindow(job: JobInfo, onHide: () -> Unit) {
    val c = LocalReaderColors.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val seenAt = remember { System.currentTimeMillis() }
    LaunchedEffect(job.running) { while (isActive) { now = System.currentTimeMillis(); delay(1000) } } // keeps "Running for ..." moving
    val text = JobTextBuilder.describe(job, if (job.running) now - seenAt else 0L)
    val tint = if (text.phase == "failed") c.danger else c.accent

    Dialog(onDismissRequest = onHide, properties = DialogProperties(dismissOnClickOutside = false)) {
        DialogCard(if (job.kind == "delete") Icon.Trash else if (text.phase == "running") Icon.Reset else Icon.Download, tint = tint) {
            Text(text.title, color = c.text, fontFamily = ReaderFonts.newsreader, fontSize = 22.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            if (job.novel.isNotEmpty()) Text(job.novel, color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 13.sp, textAlign = TextAlign.Center)
            if (text.phase == "running") {
                LinearProgressIndicator(color = c.accent, trackColor = c.border, modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)))
            }
            Text(text.status, color = c.text, fontFamily = ReaderFonts.ui, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (text.latest.isNotEmpty()) Text(text.latest, color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 13.sp, textAlign = TextAlign.Center)
            if (text.message.isNotEmpty()) Text(text.message, color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 12.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            DialogButton(text.button, primary = true, onClick = onHide)
        }
    }
}

/** A short message (the page's showMessage). */
@Composable
fun NoticeDialog(text: String, onDismiss: () -> Unit) {
    val c = LocalReaderColors.current
    Dialog(onDismissRequest = onDismiss) {
        DialogCard(Icon.Moon) {
            Text(text, color = c.text, fontFamily = ReaderFonts.ui, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 4.dp))
            DialogButton("OK", primary = true, onClick = onDismiss)
        }
    }
}
