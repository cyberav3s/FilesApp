package com.filesapp.feature.search.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.filesapp.feature.search.api.SearchRoute

fun NavGraphBuilder.searchScreen(onBack: () -> Unit, onOpenFile: (com.filesapp.core.model.FileItem) -> Unit) {
    composable<SearchRoute> { SearchDestination(onBack, onOpenFile) }
}

@Composable
internal fun SearchDestination(
    onBack: () -> Unit,
    onOpenFile: (com.filesapp.core.model.FileItem) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SearchScreen(
        uiState = state,
        onAction = viewModel::onAction,
        onBack = onBack,
        onFileClick = { item ->
            viewModel.onAction(SearchAction.ResultOpened)
            onOpenFile(item)
        },
        modifier = modifier,
    )
}
