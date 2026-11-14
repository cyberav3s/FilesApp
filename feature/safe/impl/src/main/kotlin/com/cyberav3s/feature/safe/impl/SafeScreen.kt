package com.cyberav3s.feature.safe.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingState
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.ActionBarItem
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesActionBar
import com.cyberav3s.core.designsystem.component.FilesBanner
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesProgressBar
import com.cyberav3s.core.designsystem.component.FilesTextButton
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.security.SafeItem
import com.cyberav3s.core.security.VaultManager
import com.cyberav3s.core.ui.FileRow
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.feature.safe.api.SafeRoute

fun NavGraphBuilder.safeScreen(onBack: () -> Unit, onOpenFile: (FileItem) -> Unit) {
    composable<SafeRoute> { SafeDestination(onBack, onOpenFile) }
}

@Composable
private fun SafeDestination(onBack: () -> Unit, onOpenFile: (FileItem) -> Unit, vm: SafeViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.onAction(SafeAction.Picked(uris.map { it.toString() }))
    }
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            fun toast(text: String) = com.cyberav3s.core.designsystem.component.FilesMessages.show(context, text)
            val res = context.resources
            when (e) {
                is SafeEvent.OpenFile -> onOpenFile(e.item)
                SafeEvent.LaunchPicker -> picker.launch(arrayOf("*/*"))
                SafeEvent.Close -> onBack()
                SafeEvent.PinChanged -> toast(res.getString(R.string.safe_pin_changed))
                SafeEvent.OpenFailed -> toast(res.getString(R.string.safe_open_failed))
                is SafeEvent.Imported -> {
                    val r = e.result
                    if (r.imported > 0) toast(res.getQuantityString(R.plurals.safe_imported, r.imported, r.imported))
                    if (r.originalsKept > 0) toast(res.getQuantityString(R.plurals.safe_originals_kept, r.originalsKept, r.originalsKept))
                    if (r.failed > 0) toast(res.getQuantityString(R.plurals.safe_import_failed, r.failed, r.failed))
                }
                is SafeEvent.Authenticate -> {
                    val activity = context.findFragmentActivity()
                    if (activity == null) vm.onBiometricCancelled(e.purpose)
                    else activity.authenticateWithBiometric(
                        cipher = e.cipher,
                        title = res.getString(if (e.purpose == BiometricPurpose.Unlock) R.string.safe_bio_unlock_title else R.string.safe_bio_enroll_title),
                        subtitle = res.getString(if (e.purpose == BiometricPurpose.Unlock) R.string.safe_bio_unlock_subtitle else R.string.safe_bio_enroll_subtitle),
                        negativeText = res.getString(if (e.purpose == BiometricPurpose.Unlock) R.string.safe_bio_use_pin else R.string.safe_cancel),
                        onSuccess = { c -> vm.onAction(SafeAction.BiometricSucceeded(e.purpose, c)) },
                        onCancelled = { vm.onBiometricCancelled(e.purpose) },
                        onError = { msg -> toast(msg.toString()) },
                    )
                }
                SafeEvent.BiometricInvalidated -> toast(res.getString(R.string.safe_bio_invalidated))
                is SafeEvent.BiometricToggled -> toast(res.getString(if (e.enabled) R.string.safe_bio_on else R.string.safe_bio_off))
                is SafeEvent.Restored -> {
                    if (e.count > 0) toast(res.getQuantityString(R.plurals.safe_restored, e.count, e.count))
                    if (e.failed > 0) toast(res.getQuantityString(R.plurals.safe_restore_failed, e.failed, e.failed))
                }
            }
        }
    }
    LaunchedEffect(state.biometricEnabled, state.prompt is PinPrompt.Enter) {
        if (state.biometricEnabled && state.prompt is PinPrompt.Enter) vm.onAction(SafeAction.UseBiometric(automatic = true))
    }
    BackHandler(enabled = state.selection.isNotEmpty()) { vm.onAction(SafeAction.ClearSelection) }
    BackHandler(enabled = state.prompt is PinPrompt.Change) { vm.onAction(SafeAction.CancelChangePin) }
    BackHandler(enabled = state.unlocked && state.selection.isEmpty() && state.path.isNotEmpty()) { vm.onAction(SafeAction.Up) }
    SafeScreen(state, vm::onAction, onBack)
}

@Composable
internal fun SafeScreen(state: SafeUiState, onAction: (SafeAction) -> Unit, onBack: () -> Unit) {
    val colors = FilesTheme.colors
    Box(Modifier.fillMaxSize().background(colors.bgApp)) {
        when {
            state.loading -> FilesLoadingState()
            state.prompt != null -> PinGate(state, state.prompt, onAction, onBack)
            else -> Contents(state, onAction, onBack)
        }
        Overlays(state, onAction)
    }
}

@Composable
private fun PinGate(state: SafeUiState, prompt: PinPrompt, onAction: (SafeAction) -> Unit, onBack: () -> Unit) {
    val lockedFor = (prompt as? PinPrompt.Enter)?.lockedUntilMillis?.let { (it - state.nowMillis).coerceAtLeast(0L) } ?: 0L
    val keyLost = (prompt as? PinPrompt.Enter)?.keyLost == true
    val (title, subtitle, isError) = pinTexts(prompt, lockedFor)
    val error = isError && state.enteredDigits == 0
    val back = if (prompt is PinPrompt.Change) ({ onAction(SafeAction.CancelChangePin) }) else onBack

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        FilesTopBar(stringResource(R.string.safe_title), back, stringResource(R.string.safe_back))
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            PinHeader(title, subtitle, showLock = prompt !is PinPrompt.Create, isError = isError, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(32.dp))
            if (keyLost) FilesPrimaryButton(stringResource(R.string.safe_reset), { onAction(SafeAction.RequestReset) }, Modifier.padding(horizontal = 32.dp))
            else PinDots(state.enteredDigits, VaultManager.PIN_LENGTH, error)
        }
        if (!keyLost) {
            PinKeypad(
                onDigit = { onAction(SafeAction.Digit(it)) },
                onBackspace = { onAction(SafeAction.Backspace) },
                enabled = !state.verifying && lockedFor == 0L,
                onBiometric = if (prompt is PinPrompt.Enter && state.biometricEnabled && !state.verifying) ({ onAction(SafeAction.UseBiometric()) }) else null,
            )
            Box(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 56.dp), contentAlignment = Alignment.Center) {
                if (prompt is PinPrompt.Enter) FilesTextButton(stringResource(R.string.safe_forgot_pin), { onAction(SafeAction.RequestReset) })
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(16.dp))
    }
}

@Composable
private fun pinTexts(prompt: PinPrompt, lockedForMillis: Long): Triple<String, String?, Boolean> = when (prompt) {
    is PinPrompt.Create -> when {
        prompt.mismatch -> Triple(stringResource(R.string.safe_create_title), stringResource(R.string.safe_pins_dont_match), true)
        prompt.confirming -> Triple(stringResource(R.string.safe_confirm_title), stringResource(R.string.safe_create_body), false)
        else -> Triple(stringResource(R.string.safe_create_title), stringResource(R.string.safe_create_body), false)
    }
    is PinPrompt.Enter -> when {
        prompt.keyLost -> Triple(stringResource(R.string.safe_key_lost_title), stringResource(R.string.safe_key_lost_body), false)
        lockedForMillis > 0 -> {
            val s = ((lockedForMillis + 999) / 1000).toInt()
            Triple(stringResource(R.string.safe_too_many), stringResource(R.string.safe_try_again_in, s / 60, s % 60), true)
        }
        prompt.attemptsLeft != null && prompt.attemptsLeft > 0 ->
            Triple(stringResource(R.string.safe_wrong_pin), pluralStringResource(R.plurals.safe_attempts_left, prompt.attemptsLeft, prompt.attemptsLeft), true)
        else -> Triple(stringResource(R.string.safe_enter_title), null, false)
    }
    is PinPrompt.Change -> {
        val title = stringResource(
            when (prompt.step) {
                ChangeStep.Current -> R.string.safe_change_current
                ChangeStep.New -> R.string.safe_change_new
                ChangeStep.Confirm -> R.string.safe_confirm_title
            },
        )
        when (prompt.error) {
            ChangeError.WrongCurrent -> Triple(title, stringResource(R.string.safe_wrong_pin), true)
            ChangeError.Mismatch -> Triple(title, stringResource(R.string.safe_pins_dont_match), true)
            null -> Triple(title, null, false)
        }
    }
}

@Composable
private fun Contents(state: SafeUiState, onAction: (SafeAction) -> Unit, onBack: () -> Unit) {
    val colors = FilesTheme.colors
    val selecting = state.selection.isNotEmpty()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            FilesTopBar(
                title = when {
                    selecting -> stringResource(R.string.safe_selected, state.selection.size)
                    state.path.isNotEmpty() -> state.path.last().name
                    else -> stringResource(R.string.safe_title)
                },
                onBack = when {
                    selecting -> ({ onAction(SafeAction.ClearSelection) })
                    state.path.isNotEmpty() -> ({ onAction(SafeAction.Up) })
                    else -> onBack
                },
                backDescription = stringResource(R.string.safe_back),
            ) {
                if (selecting) {
                    FilesIconButton(FilesIcons.Check, stringResource(R.string.safe_select_all), { onAction(SafeAction.SelectAll) })
                } else {
                    FilesIconButton(FilesIcons.FolderNew, stringResource(R.string.safe_new_folder), { onAction(SafeAction.NewFolder) })
                    FilesIconButton(FilesIcons.Add, stringResource(R.string.safe_add_files), { onAction(SafeAction.AddFiles) })
                    FilesIconButton(FilesIcons.More, stringResource(R.string.safe_more), { onAction(SafeAction.ShowMenu) })
                }
            }
            if (state.items.isEmpty() && state.path.isNotEmpty()) {
                Box(Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.Center) {
                    FilesHero(FilesIcons.FolderRound, stringResource(R.string.safe_folder_empty_title), stringResource(R.string.safe_folder_empty_body))
                }
            } else if (state.items.isEmpty()) {
                EmptySafe(onAdd = { onAction(SafeAction.AddFiles) })
            } else {
                if (state.path.isEmpty()) {
                    FilesBanner(FilesIcons.LockRound, stringResource(R.string.safe_banner), Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                } else {
                    Text(
                        (listOf(stringResource(R.string.safe_title)) + state.path.map { it.name }).joinToString("  ›  "),
                        Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelMedium, color = colors.textTertiary, maxLines = 1,
                    )
                }
                LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 120.dp)) {
                    items(state.items, key = { it.id }) { item ->
                        FileRow(
                            item = item.asRowItem(state.childCounts[item.id] ?: 0),
                            onClick = { onAction(SafeAction.Open(item)) },
                            selected = item.id in state.selection,
                            onLongClick = { onAction(SafeAction.Toggle(item)) },
                            onMoreClick = if (selecting) null else ({ onAction(SafeAction.ShowOptions(item)) }),
                        )
                    }
                }
            }
        }
        if (selecting) {
            FilesActionBar(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
                items = listOf(
                    ActionBarItem(FilesIcons.Restore, stringResource(R.string.safe_move_out), { onAction(SafeAction.Restore(state.targets)) }),
                    ActionBarItem(FilesIcons.DeleteForever, stringResource(R.string.safe_delete), { onAction(SafeAction.RequestDelete(state.targets)) }),
                ),
            )
        }
    }
}

private fun SafeItem.asRowItem(children: Int) = FileItem(
    path = "safe:$id", name = name, isDirectory = isDirectory, sizeBytes = sizeBytes,
    modifiedMillis = modifiedMillis.takeIf { it > 0 } ?: addedAtMillis, kind = kind,
    childCount = if (isDirectory) children else null,
)

@Composable
private fun EmptySafe(onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(0.8f))
        FilesHero(FilesIcons.LockRound, stringResource(R.string.safe_empty_title), stringResource(R.string.safe_empty_body))
        Spacer(Modifier.height(64.dp))
        FilesPrimaryButton(stringResource(R.string.safe_add_files), onAdd, Modifier.padding(horizontal = 56.dp))
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Overlays(state: SafeUiState, onAction: (SafeAction) -> Unit) {
    val dismiss = { onAction(SafeAction.Dismiss) }
    when (val ov = state.overlay) {
        SafeOverlay.NewFolder -> SafeNewFolderDialog(onDismiss = dismiss, onCreate = { onAction(SafeAction.CreateFolder(it)) })
        SafeOverlay.Menu -> FilesBottomSheet(dismiss) {
            SheetTitle(stringResource(R.string.safe_title))
            SheetRow(stringResource(R.string.safe_change_pin), { onAction(SafeAction.ChangePin) }, icon = FilesIcons.Key)
            if (state.biometricAvailable) {
                SheetRow(
                    stringResource(if (state.fingerprintOn) R.string.safe_bio_turn_off else R.string.safe_bio_turn_on),
                    { onAction(SafeAction.ToggleBiometric) }, icon = FilesIcons.Fingerprint,
                )
            }
            SheetRow(stringResource(R.string.safe_lock_now), { onAction(SafeAction.LockNow) }, icon = FilesIcons.LockRound)
            SheetRow(stringResource(R.string.safe_reset), { onAction(SafeAction.RequestReset) }, icon = FilesIcons.Warning, destructive = true)
        }
        is SafeOverlay.Options -> FilesBottomSheet(dismiss) {
            SheetTitle(ov.item.name)
            SheetRow(stringResource(R.string.safe_open), { onAction(SafeAction.Dismiss); onAction(SafeAction.Open(ov.item)) }, icon = FilesIcons.OpenWith)
            SheetRow(stringResource(R.string.safe_move_out), { onAction(SafeAction.Restore(listOf(ov.item.id))) }, icon = FilesIcons.Restore)
            SheetRow(stringResource(R.string.safe_delete), { onAction(SafeAction.RequestDelete(listOf(ov.item.id))) }, icon = FilesIcons.DeleteForever, destructive = true)
            val where = ov.item.originalPath.substringBeforeLast('/', "").ifBlank { stringResource(R.string.safe_unknown_location) }
            Text(
                stringResource(R.string.safe_item_details, formatFileSize(ov.item.sizeBytes), where),
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textTertiary,
            )
        }
        is SafeOverlay.ConfirmDelete -> FilesDialog(
            onDismissRequest = dismiss,
            title = pluralStringResource(R.plurals.safe_delete_title, ov.ids.size, ov.ids.size),
            body = stringResource(R.string.safe_delete_body),
            actions = {
                DialogButton(stringResource(R.string.safe_cancel), dismiss)
                DialogButton(stringResource(R.string.safe_delete), { onAction(SafeAction.ConfirmDelete) }, style = DialogButtonStyle.Danger)
            },
        )
        is SafeOverlay.ConfirmReset -> FilesDialog(
            onDismissRequest = dismiss,
            title = stringResource(R.string.safe_reset_title),
            body = if (ov.hiddenCount > 0) pluralStringResource(R.plurals.safe_reset_body, ov.hiddenCount, ov.hiddenCount) else stringResource(R.string.safe_reset_body_empty),
            actions = {
                DialogButton(stringResource(R.string.safe_cancel), dismiss)
                DialogButton(stringResource(R.string.safe_reset_confirm), { onAction(SafeAction.ConfirmReset) }, style = DialogButtonStyle.Danger)
            },
        )
        SafeOverlay.OfferBiometric -> FilesDialog(
            onDismissRequest = dismiss,
            title = stringResource(R.string.safe_bio_offer_title),
            body = stringResource(R.string.safe_bio_offer_body),
            actions = {
                DialogButton(stringResource(R.string.safe_bio_not_now), dismiss)
                DialogButton(stringResource(R.string.safe_bio_turn_on_short), { onAction(SafeAction.AcceptBiometricOffer) }, style = DialogButtonStyle.Primary)
            },
        )
        null -> Unit
    }
    state.progress?.let { p ->
        FilesDialog(
            onDismissRequest = {},
            dismissible = false,
            title = stringResource(if (p.restoring) R.string.safe_progress_restore else R.string.safe_progress_import),
            content = {
                val v = p.progress
                Text(v?.name ?: stringResource(R.string.safe_progress_preparing), style = MaterialTheme.typography.bodyMedium, color = FilesTheme.colors.textSecondary, maxLines = 1)
                Spacer(Modifier.height(12.dp))
                FilesProgressBar(v?.fraction ?: 0f)
                if (v != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.safe_progress_count, v.index + 1, v.total), style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textTertiary)
                }
            },
            actions = { DialogButton(stringResource(R.string.safe_cancel), { onAction(SafeAction.CancelProgress) }) },
        )
    }
}

@Composable
private fun SafeNewFolderDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var value by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = androidx.compose.ui.text.input.TextFieldValue.Saver) { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val valid = value.text.isNotBlank() && !value.text.contains('/')
    FilesDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.safe_new_folder),
        body = null,
        content = {
            com.cyberav3s.core.designsystem.component.FilesTextField(
                value = value, onValueChange = { value = it }, suffix = null, error = null,
                onDone = { if (valid) onCreate(value.text.trim()) }, focusRequester = focus,
            )
        },
        actions = {
            DialogButton(stringResource(R.string.safe_cancel), onDismiss)
            DialogButton(
                stringResource(R.string.safe_create), { onCreate(value.text.trim()) },
                style = DialogButtonStyle.Primary, enabled = valid,
            )
        },
    )
}
