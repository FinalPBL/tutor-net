package com.tutornet.app.core.design.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * TutorNET Design System - Spacing Tokens
 */
data class SpacingTokens(
    val none: Dp = 0.dp,
    val extraSmall: Dp = 4.dp,
    val small: Dp = 8.dp,
    val mediumSmall: Dp = 12.dp,
    val medium: Dp = 16.dp,
    val large: Dp = 24.dp,
    val extraLarge: Dp = 32.dp,
    val huge: Dp = 48.dp
)

val LocalSpacing = staticCompositionLocalOf { SpacingTokens() }

val Spacing: SpacingTokens
    @Composable
    @ReadOnlyComposable
    get() = LocalSpacing.current
