package com.cyberav3s.feature.contacts.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingState
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesTextField
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.docs.VCardVersion
import com.cyberav3s.feature.contacts.api.ContactsExportRoute

fun NavGraphBuilder.contactsExportScreen(onBack: () -> Unit, onCreated: (path: String) -> Unit) {
    composable<ContactsExportRoute> {
        val vm: ContactsExportViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.reload() }
        LaunchedEffect(vm) {
            vm.saved.collect { path ->
                if (path == null) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.contacts_export_failed)
                else { com.cyberav3s.core.designsystem.component.FilesMessages.show(context, context.getString(R.string.contacts_saved, path.substringAfterLast('/'))); onCreated(path) }
            }
        }
        ContactsExportScreen(state, vm, onBack) { permission.launch(Manifest.permission.READ_CONTACTS) }
    }
}

@Composable
internal fun ContactsExportScreen(state: ExportUiState, vm: ContactsExportViewModel?, onBack: () -> Unit, onRequestPermission: () -> Unit) {
    val colors = FilesTheme.colors
    Box(Modifier.fillMaxSize().background(colors.bgApp)) {
        Column(Modifier.fillMaxSize()) {
            FilesTopBar(stringResource(R.string.contacts_export_title), onBack, stringResource(R.string.contacts_back), navigationIcon = FilesIcons.Close) {
                if (state.contacts.isNotEmpty()) FilesIconButton(FilesIcons.Check, stringResource(R.string.contacts_select_all), { vm?.toggleAll() })
            }
            when {
                !state.hasPermission -> Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.weight(1f))
                    FilesHero(FilesIcons.Contacts, stringResource(R.string.contacts_perm_title), stringResource(R.string.contacts_perm_export_body))
                    Spacer(Modifier.weight(1f))
                    FilesPrimaryButton(stringResource(R.string.contacts_perm_allow), onRequestPermission)
                    Spacer(Modifier.height(40.dp))
                }
                state.loading -> Box(Modifier.weight(1f)) { FilesLoadingState() }
                else -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 120.dp)) {
                    items(state.contacts, key = { it.contactId }) { p -> ContactRow(p.contact, { vm?.toggle(p.contactId) }, selected = p.contactId in state.selection) }
                    if (state.contacts.isEmpty()) item {
                        Text(stringResource(R.string.contacts_phone_empty), Modifier.fillMaxWidth().padding(top = 48.dp), textAlign = TextAlign.Center, color = colors.textTertiary)
                    }
                }
            }
        }
        if (state.hasPermission && state.selection.isNotEmpty()) Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp)) {
            FilesPrimaryButton(pluralStringResource(R.plurals.contacts_export_n, state.selection.size, state.selection.size), { vm?.showSheet(true) }, enabled = !state.busy)
        }
    }
    if (state.sheet) FilesBottomSheet({ vm?.showSheet(false) }) {
        SheetTitle(stringResource(R.string.contacts_create_vcf_title))
        Text(stringResource(R.string.contacts_version), Modifier.padding(top = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(VCardVersion.V30, VCardVersion.V40, VCardVersion.V21).forEach { v ->
                ChoiceChip(stringResource(R.string.contacts_vcard_version, v.label), state.version == v) { vm?.setVersion(v) }
            }
        }
        Text(stringResource(R.string.contacts_file_name), Modifier.padding(top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        var name by remember { mutableStateOf(TextFieldValue(state.effectiveName)) }
        FilesTextField(name, { name = it; vm?.setName(it.text) })
        Spacer(Modifier.height(16.dp))
        FilesPrimaryButton(stringResource(R.string.contacts_create_vcf), { vm?.create() }, enabled = name.text.isNotBlank())
        Spacer(Modifier.height(8.dp))
    }
}
