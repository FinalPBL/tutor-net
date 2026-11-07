package com.tutornet.app.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun AppNavigation(modifier: Modifier = Modifier) {
    // Navigation shell; displays foundation startup screen for Phase 01
    FoundationScreen(modifier = modifier)
}
