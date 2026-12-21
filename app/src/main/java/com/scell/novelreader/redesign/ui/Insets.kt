package com.scell.novelreader.redesign.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The app hides the status bar (it draws its own clock instead), but keeps the space the bar would take so
 * nothing slides under the camera cut-out: the status bar's height even while it is hidden.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Modifier.statusAreaPadding(): Modifier = windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
