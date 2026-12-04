package com.tutornet.app.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.tutornet.app.feature.auth.data.RealAuthRepository
import com.tutornet.app.feature.auth.presentation.login.LoginRoute
import com.tutornet.app.feature.auth.presentation.login.LoginViewModel

@Composable
fun AppNavigation(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember(context) { RealAuthRepository(context) }
    val viewModel = remember(repository) { LoginViewModel(repository) }
    LoginRoute(viewModel, {}, {}, {}, modifier)
}
