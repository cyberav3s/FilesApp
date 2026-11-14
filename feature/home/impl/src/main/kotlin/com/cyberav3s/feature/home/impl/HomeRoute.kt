package com.cyberav3s.feature.home.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.feature.home.api.HomeRoute

fun NavGraphBuilder.homeScreen(navigator: HomeNavigator) {
    composable<HomeRoute> { HomeDestination(navigator) }
}

@Composable
internal fun HomeDestination(
    navigator: HomeNavigator,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    HomeScreen(state, viewModel::onAction, navigator, modifier, account)
}
