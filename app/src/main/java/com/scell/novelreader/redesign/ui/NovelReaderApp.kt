package com.scell.novelreader.redesign.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scell.novelreader.redesign.ui.components.Ico
import com.scell.novelreader.redesign.ui.lock.NightLockScreen
import com.scell.novelreader.redesign.ui.components.Icon
import com.scell.novelreader.redesign.ui.theme.LocalReaderColors
import com.scell.novelreader.redesign.ui.theme.ReaderFonts
import com.scell.novelreader.redesign.ui.theme.ReaderTheme

/** The whole Compose UI: the reader, the library on top of it, or the storage-permission screen. */
@Composable
fun NovelReaderApp(
    vm: ReaderViewModel,
    appVersion: String,
    onRequestPermission: () -> Unit,
    onFetch: () -> Unit,
    onDeleteChapters: (Int) -> Unit,
    onUpdateAction: (String) -> Unit,
    onAutoUpdate: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
) {
    ReaderTheme(vm.appearance) {
        val c = LocalReaderColors.current
        // The lock closes the menu and any panel underneath it.
        LaunchedEffect(vm.lock.visible, vm.session.breakDue) { if (vm.lock.visible || vm.session.breakDue) vm.closePanels() }
        Box(Modifier.fillMaxSize().background(c.bg)) {
            if (!vm.hasPermission) {
                PermissionScreen(onRequestPermission)
            } else {
                ReaderScreen(vm, appVersion, onFetch, onDeleteChapters, onUpdateAction, onAutoUpdate, onCheckUpdate)
                AnimatedVisibility(vm.libraryOpen, enter = fadeIn(), exit = fadeOut()) {
                    LibraryScreen(vm, onClose = { vm.libraryOpen = false })
                }
                val opening = vm.openingNovel
                if (opening != null) LoadingScreen("Opening $opening", if (vm.openingProgress.isEmpty()) "" else "${vm.openingProgress} chapters")
                else if (!vm.novelsLoaded) LoadingScreen("Your library is rising", "Looking for novels in your Novel folder.")
                // The fetch / delete progress window, and short messages, sit above everything.
                val job = vm.job
                // (dialogs are separate windows, so they are held back while the night lock is up)
                if (!vm.lock.visible && !vm.session.breakDue) {
                    if (vm.jobWindowOpen && job != null) JobWindow(job, onHide = { vm.jobWindowOpen = false })
                    vm.notice?.let { NoticeDialog(it, onDismiss = { vm.notice = null }) }
                }
            }
            // The reading-limit screen, and over everything (permission screen included) the night lock.
            if (vm.session.breakDue) BreakOverlay(onDismiss = { vm.session.dismissBreak() })
            if (vm.lock.visible) NightLockScreen(vm.lock)
        }
    }
}

/** Shown while a novel's chapters are being read, so it is clear something is happening. Takes all touches. */
@Composable
private fun LoadingScreen(title: String, detail: String) {
    val c = LocalReaderColors.current
    androidx.activity.compose.BackHandler {}
    Column(
        Modifier.fillMaxSize().background(c.bg)
            .clickable(interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {},
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.material3.CircularProgressIndicator(color = c.accent)
        Spacer(Modifier.height(18.dp))
        Text(title, color = c.text, fontFamily = ReaderFonts.newsreader, fontSize = 20.sp, textAlign = TextAlign.Center)
        if (detail.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(detail, color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

/** First run: the app needs access to the Novel folder in shared storage. */
@Composable
private fun PermissionScreen(onAllow: () -> Unit) {
    val c = LocalReaderColors.current
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Ico(Icon.Moon, c.muted, 44.dp)
        Spacer(Modifier.height(18.dp))
        Text("Allow access to your novels", color = c.text, fontFamily = ReaderFonts.newsreader, fontSize = 26.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(
            "Novel Reader reads the chapters you keep in the Novel folder of your phone's storage. It needs access to files to open them.",
            color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 21.sp,
        )
        Spacer(Modifier.height(24.dp))
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(shape).background(c.accentSoft)
                .border(BorderStroke(1.dp, c.accentLine), shape).clickable(onClick = onAllow),
            contentAlignment = Alignment.Center,
        ) { Text("Allow access", color = c.accentStrong, fontFamily = ReaderFonts.ui, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}
