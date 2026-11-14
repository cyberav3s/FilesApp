package com.cyberav3s.feature.browser.impl

import kotlinx.coroutines.delay
import com.cyberav3s.core.designsystem.component.FilesSnackbar
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.Alignment
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.ui.openWithChooser
import com.cyberav3s.core.ui.shareFiles
import com.cyberav3s.feature.browser.api.BrowserRoute
import com.cyberav3s.feature.browser.api.PickerKind
import com.cyberav3s.feature.browser.api.PickerRoute

fun NavGraphBuilder.browserScreen(
    onBack: () -> Unit,
    onOpenFolder: (path: String) -> Unit,
    onCrumb: (path: String) -> Unit,
    onSearch: () -> Unit,
    onPickDestination: (PickerKind, List<String>) -> Unit,
    onOpenFile: (com.cyberav3s.core.model.FileItem) -> Unit,
    onAddToSafe: (List<String>) -> Unit,
    onSendNearby: (List<String>) -> Unit,
) {
    composable<BrowserRoute> { BrowserDestination(onBack, onOpenFolder, onCrumb, onSearch, onPickDestination, onOpenFile, onAddToSafe, onSendNearby) }
}

fun NavGraphBuilder.pickerScreen(onBack: () -> Unit, onChosen: (String) -> Unit, onOpenDrive: () -> Unit = {}, onOpenServer: (Long) -> Unit = {}) {
    composable<PickerRoute> { PickerDestination(onBack, onChosen, onOpenDrive, onOpenServer) }
}

@Composable
internal fun BrowserDestination(
    onBack: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onCrumb: (String) -> Unit,
    onSearch: () -> Unit,
    onPickDestination: (PickerKind, List<String>) -> Unit,
    onOpenFile: (com.cyberav3s.core.model.FileItem) -> Unit,
    onAddToSafe: (List<String>) -> Unit,
    onSendNearby: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BrowserViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is BrowserEvent.OpenItem -> if (event.item.isDirectory) onOpenFolder(event.item.path) else onOpenFile(event.item)
                is BrowserEvent.OpenWith -> if (!context.openWithChooser(event.item)) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.msg_cannot_open)
                is BrowserEvent.Share -> if (!context.shareFiles(event.paths)) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.msg_failed)
                is BrowserEvent.PickDestination -> onPickDestination(event.kind, event.paths)
                is BrowserEvent.AddToSafe -> onAddToSafe(event.paths)
                is BrowserEvent.SendNearby -> onSendNearby(event.paths)
                is BrowserEvent.Message -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, event.res)
                is BrowserEvent.PluralMessage -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, context.resources.getQuantityString(event.res, event.count, event.count))
                is BrowserEvent.Trashed -> com.cyberav3s.core.designsystem.component.FilesMessages.show(
                    context.resources.getQuantityString(R.plurals.msg_moved_to_trash, event.ids.size, event.ids.size),
                    actionLabel = context.getString(R.string.msg_undo),
                ) { viewModel.undoTrash(event.ids) }
            }
        }
    }

    Box(modifier.fillMaxSize()) {
        BrowserScreen(state, viewModel::onAction, onBack, onSearch, onCrumb)
    }
}
