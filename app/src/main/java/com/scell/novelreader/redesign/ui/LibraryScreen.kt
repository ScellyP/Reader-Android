package com.scell.novelreader.redesign.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scell.novelreader.redesign.ui.components.Ico
import com.scell.novelreader.redesign.ui.components.Icon
import com.scell.novelreader.redesign.ui.theme.LocalReaderColors
import com.scell.novelreader.redesign.ui.theme.ReaderFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Your lunar library": every folder in Novel as a cover card (the novel picker of the page).
 * Cards are at least 132dp wide, 22dp apart down and 16dp across, with a 2:3 cover.
 */
@Composable
fun LibraryScreen(vm: ReaderViewModel, onClose: () -> Unit) {
    val c = LocalReaderColors.current
    val canClose = vm.novel != null
    // The page lets the picker be left only when a novel is already open (nothing to go back to otherwise).
    androidx.activity.compose.BackHandler(enabled = canClose, onBack = onClose)

    Box(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            // Swallow taps so nothing behind the library reacts.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(132.dp),
            modifier = Modifier.fillMaxSize().statusAreaPadding().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(bottom = 6.dp)) {
                    Text(
                        "Your lunar library", color = c.text, fontFamily = ReaderFonts.newsreader,
                        fontSize = 28.sp, fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(4.dp))
                    val n = vm.novels.size
                    Text(
                        if (!vm.novelsLoaded) "Looking for novels\u2026" else if (n == 1) "1 novel" else "$n novels",
                        color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 13.sp,
                    )
                }
            }
            if (vm.novelsLoaded && vm.novels.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "No novels yet. Put a folder of .txt chapters in the Novel folder of your phone's storage, one folder per novel.",
                        color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
            items(vm.novels, key = { it }) { name -> NovelCard(vm, name, current = name == vm.novel) { vm.openNovel(name) } }
        }
    }
}

@Composable
private fun NovelCard(vm: ReaderViewModel, name: String, current: Boolean, onClick: () -> Unit) {
    val c = LocalReaderColors.current
    var cover by remember(name) { mutableStateOf(vm.covers.cached(name)) }
    LaunchedEffect(name) {
        if (cover == null && !vm.covers.knownMissing(name)) cover = withContext(Dispatchers.IO) { vm.covers.load(name) }
    }
    Column(
        Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val shape = RoundedCornerShape(12.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(c.panel2)
                .border(BorderStroke(if (current) 1.5.dp else 1.dp, if (current) c.accentLine else c.borderStrong), shape),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = cover
            if (bmp != null) {
                Image(bmp.asImageBitmap(), contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        name.firstOrNull()?.uppercase() ?: "?", color = c.faint, fontFamily = ReaderFonts.newsreader,
                        fontSize = 34.sp, fontWeight = FontWeight.Bold,
                    )
                    Ico(Icon.Planet, c.faint, 22.dp)
                }
            }
        }
        Text(
            name, color = c.text, fontFamily = ReaderFonts.ui, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Start, lineHeight = 18.sp,
        )
        vm.lastChapterLabel(name)?.let {
            Text(it, color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
