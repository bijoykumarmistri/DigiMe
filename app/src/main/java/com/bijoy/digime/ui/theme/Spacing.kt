package com.bijoy.digime.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Portrait-friendly spacing tokens for consistent card padding, screen margins,
 * and vertical rhythm across DigiMe screens.
 */
@Immutable
data class DigiMeSpacing(
    val xSmall: Dp = 4.dp,
    val small: Dp = 8.dp,
    val medium: Dp = 12.dp,
    val screenHorizontal: Dp = 16.dp,
    val cardPadding: Dp = 16.dp,
    val sectionGap: Dp = 16.dp,
    val large: Dp = 24.dp,
    val cardCornerRadius: Dp = 20.dp
)

val LocalDigiMeSpacing = staticCompositionLocalOf { DigiMeSpacing() }
