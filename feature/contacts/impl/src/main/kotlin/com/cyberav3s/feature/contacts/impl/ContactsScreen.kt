package com.cyberav3s.feature.contacts.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingState
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesProgressBar
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import com.cyberav3s.core.designsystem.component.FilesTextField
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.docs.VContact
import com.cyberav3s.core.ui.shareFiles
import com.cyberav3s.feature.contacts.api.ContactsRoute
import java.io.ByteArrayOutputStream


fun NavGraphBuilder.contactsScreen(onBack: () -> Unit, onViewAsText: (String) -> Unit, onExportPhoneContacts: (folder: String) -> Unit) {
    composable<ContactsRoute> {
        val vm: ContactsViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> vm.onPermissionResult(r.values.all { it }) }
        LaunchedEffect(vm) {
            vm.events.collect { e ->
                when (e) {
                    is ContactsEvent.Share -> context.shareFiles(listOf(e.path))
                    is ContactsEvent.Saved -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, context.getString(R.string.contacts_saved, e.path.substringAfterLast('/')))
                    ContactsEvent.RemoveFailed -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.contacts_remove_failed)
                    ContactsEvent.NeedsPermission -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.contacts_permission_denied, long = true)
                }
            }
        }
        BackHandler { if (!vm.back()) onBack() }
        ContactsScreen(
            state = state,
            vm = vm,
            onBack = { if (!vm.back()) onBack() },
            onAllowAccess = { permissions.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)) },
            onViewAsText = { onViewAsText(state.path) },
            onExportPhoneContacts = { onExportPhoneContacts(state.path.substringBeforeLast('/')) },
            onOpenContactsApp = { context.startSafely(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)) },
            onIntent = context::startSafely,
        )
    }
}

private fun Context.startSafely(intent: Intent) {
    try { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) {
        com.cyberav3s.core.designsystem.component.FilesMessages.show(this, R.string.contacts_no_app)
    }
}

@Composable
internal fun ContactsScreen(
    state: ContactsUiState,
    vm: ContactsViewModel?,
    onBack: () -> Unit,
    onAllowAccess: () -> Unit,
    onViewAsText: () -> Unit,
    onExportPhoneContacts: () -> Unit,
    onOpenContactsApp: () -> Unit,
    onIntent: (Intent) -> Unit,
) {
    val colors = FilesTheme.colors
    Box(Modifier.fillMaxSize().background(colors.bgApp)) {
        when {
            state.loading -> FilesLoadingState()
            state.result != null -> ResultPage(state.result, onOpenContactsApp, { vm?.dismissResult() })
            state.contacts.isEmpty() && (state.broken == 0 || state.unreadable) -> HeroPage(
                state.name, onBack, FilesIcons.Contacts, stringResource(R.string.contacts_empty_title), stringResource(R.string.contacts_empty_body),
                stringResource(R.string.contacts_view_text) to onViewAsText, stringResource(R.string.contacts_close) to onBack,
            )
            state.showCorrupt -> CorruptPage(state, onBack, onViewAsText) { vm?.acknowledgeCorrupt() }
            state.permissionFor != null -> PermissionPage(state.name, onBack, onAllowAccess) { vm?.viewOnly() }
            state.qr != null -> state.contacts.getOrNull(state.qr)?.let { QrPage(it, onBack, { png -> vm?.saveQr(state.qr, png) }, { vm?.share(listOf(state.qr)) }) }
            state.detail != null -> state.contacts.getOrNull(state.detail)?.let { DetailPage(it, state, vm, onBack, onIntent) }
            else -> ListPage(state, vm, onBack, onExportPhoneContacts)
        }
    }
    state.importSheet?.let { ImportSheet(it, vm) }
    state.progress?.let { p ->
        FilesDialog(onDismissRequest = {}, title = stringResource(R.string.contacts_importing), dismissible = false,
            content = {
                Text(p.current, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                Spacer(Modifier.height(14.dp))
                FilesProgressBar(if (p.total == 0) 0f else p.done / p.total.toFloat())
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.contacts_progress, p.done, p.total), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
            },
            actions = { DialogButton(stringResource(R.string.contacts_cancel), { vm?.cancelImport() }) },
        )
    }
    state.duplicate?.let { d ->
        FilesDialog(
            onDismissRequest = { vm?.resolveDuplicate(null) },
            title = stringResource(R.string.contacts_dup_title),
            body = stringResource(R.string.contacts_dup_body, d.existing.contact.displayName),
            content = { FilesSecondaryButton(stringResource(R.string.contacts_keep_both), { vm?.resolveDuplicate(Conflict.KeepBoth) }) },
            actions = {
                DialogButton(stringResource(R.string.contacts_skip), { vm?.resolveDuplicate(Conflict.Skip) })
                DialogButton(stringResource(R.string.contacts_merge), { vm?.resolveDuplicate(Conflict.Merge) }, style = DialogButtonStyle.Primary)
            },
        )
    }
    if (state.confirmRemove) {
        val n = state.selection?.size ?: 0
        FilesDialog(
            onDismissRequest = { vm?.dismissRemove() },
            title = pluralStringResource(R.plurals.contacts_remove_title, n, n),
            body = stringResource(R.string.contacts_remove_body, state.name),
            actions = {
                DialogButton(stringResource(R.string.contacts_cancel), { vm?.dismissRemove() })
                DialogButton(stringResource(R.string.contacts_remove), { vm?.removeSelected() }, style = DialogButtonStyle.Danger)
            },
        )
    }
}

@Composable
private fun ListPage(state: ContactsUiState, vm: ContactsViewModel?, onBack: () -> Unit, onExport: () -> Unit) {
    val colors = FilesTheme.colors
    var menu by remember { mutableStateOf(false) }
    val sel = state.selection
    Column(Modifier.fillMaxSize()) {
        if (sel != null) {
            FilesTopBar(stringResource(R.string.contacts_selected, sel.size), onBack, stringResource(R.string.contacts_clear_selection), navigationIcon = FilesIcons.Close) {
                FilesIconButton(FilesIcons.Check, stringResource(R.string.contacts_select_all), { vm?.selectAll() })
            }
        } else {
            FilesTopBar(state.name, onBack, stringResource(R.string.contacts_back)) {
                FilesIconButton(FilesIcons.Search, stringResource(R.string.contacts_search), { vm?.setQuery(if (state.query == null) "" else null) })
                FilesIconButton(FilesIcons.More, stringResource(R.string.contacts_more), { menu = true })
            }
        }
        if (state.query != null && sel == null) {
            var field by remember { mutableStateOf(TextFieldValue(state.query)) }
            FilesTextField(field, { field = it; vm?.setQuery(it.text) }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        if (sel == null) Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(pluralStringResource(R.plurals.contacts_count, state.contacts.size, state.contacts.size), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            state.version?.let {
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.contacts_vcard_version, it.label), Modifier.clip(RoundedCornerShape(6.dp)).background(colors.surfaceHigh).padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
            }
            if (state.broken > 0) {
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.contacts_skipped_entries, state.broken), style = MaterialTheme.typography.labelSmall, color = colors.danger)
            }
        }
        val visible = state.visible
        Box(Modifier.weight(1f)) {
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = if (sel != null) 8.dp else 0.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(visible, key = { it }) { i ->
                    val c = state.contacts[i]
                    if (sel != null) ContactRow(c, { vm?.toggle(i) }, selected = i in sel, onLongClick = { vm?.toggle(i) })
                    else ContactRow(c, { vm?.openDetail(i) }, onLongClick = { vm?.toggle(i) })
                }
                if (visible.isEmpty()) item {
                    Text(stringResource(if (state.contacts.isEmpty()) R.string.contacts_empty else R.string.contacts_no_match), Modifier.fillMaxWidth().padding(top = 48.dp),
                        textAlign = TextAlign.Center, color = colors.textTertiary)
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
                if (sel != null) PillBar {
                    PillItem(FilesIcons.PersonAdd, stringResource(R.string.contacts_import), { vm?.requestImport(sel.sorted()) }, primary = true, enabled = !state.viewOnly)
                    PillItem(FilesIcons.Share, stringResource(R.string.contacts_share), { vm?.share(sel) })
                    PillItem(FilesIcons.Delete, stringResource(R.string.contacts_remove), { vm?.askRemove() })
                } else if (state.contacts.isNotEmpty() && !state.viewOnly) {
                    FilesPrimaryButton(stringResource(R.string.contacts_import_all), { vm?.requestImport(state.contacts.indices.toList()) })
                }
            }
        }
    }
    if (menu) FilesBottomSheet({ menu = false }) {
        SheetTitle(state.name)
        SheetRow(stringResource(R.string.contacts_select), { menu = false; vm?.selectAll() }, icon = FilesIcons.Check)
        SheetRow(stringResource(R.string.contacts_share_file), { menu = false; vm?.share(state.contacts.indices.toList()) }, icon = FilesIcons.Share)
        SheetRow(stringResource(R.string.contacts_export_phone), { menu = false; onExport() }, icon = FilesIcons.Download)
    }
}

@Composable
private fun DetailPage(c: VContact, state: ContactsUiState, vm: ContactsViewModel?, onBack: () -> Unit, onIntent: (Intent) -> Unit) {
    val colors = FilesTheme.colors
    val index = state.detail ?: return
    var menu by remember { mutableStateOf(false) }
    val phone = c.phones.firstOrNull()?.value
    val email = c.emails.firstOrNull()?.value
    Column(Modifier.fillMaxSize()) {
        FilesTopBar("", onBack, stringResource(R.string.contacts_back)) {
            FilesIconButton(FilesIcons.More, stringResource(R.string.contacts_more), { menu = true })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            ContactAvatar(c, 96.dp)
            Spacer(Modifier.height(16.dp))
            Text(c.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, textAlign = TextAlign.Center)
            listOfNotNull(c.title, c.organization).joinToString(" · ").takeIf(String::isNotEmpty)?.let {
                Spacer(Modifier.height(6.dp)); Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                QuickAction(FilesIcons.Call, stringResource(R.string.contacts_call), phone != null) { onIntent(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone)))) }
                QuickAction(FilesIcons.Sms, stringResource(R.string.contacts_message), phone != null) { onIntent(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(phone)))) }
                QuickAction(FilesIcons.Mail, stringResource(R.string.contacts_email), email != null) { onIntent(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(email)))) }
                QuickAction(FilesIcons.Share, stringResource(R.string.contacts_share), true) { vm?.share(listOf(index)) }
                QuickAction(FilesIcons.Qr, stringResource(R.string.contacts_qr), true) { vm?.openQr(index) }
            }
            Spacer(Modifier.height(28.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(horizontal = 16.dp, vertical = 4.dp)) {
                c.phones.forEach { p -> FieldRow(FilesIcons.Call, p.value, typeLabel(p.type)) { onIntent(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(p.value)))) } }
                c.emails.forEach { e -> FieldRow(FilesIcons.Mail, e.value, typeLabel(e.type)) { onIntent(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(e.value)))) } }
                c.addresses.forEach { a -> FieldRow(FilesIcons.Pin, a.value, typeLabel(a.type)) { onIntent(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(a.value)))) } }
                formatBirthday(c)?.let { FieldRow(FilesIcons.Cake, it, stringResource(R.string.contacts_birthday)) }
                c.urls.forEach { u -> FieldRow(FilesIcons.Link, u, stringResource(R.string.contacts_website)) { if (u.startsWith("http", true)) onIntent(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } }
                c.note?.let { FieldRow(FilesIcons.Notes, it, stringResource(R.string.contacts_notes)) }
            }
            Spacer(Modifier.height(if (state.viewOnly) 24.dp else 104.dp))
        }
    }
    if (!state.viewOnly) Box(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 16.dp), contentAlignment = Alignment.BottomCenter) {
        FilesPrimaryButton(stringResource(R.string.contacts_add), { vm?.requestImport(listOf(index)) })
    }
    if (menu) FilesBottomSheet({ menu = false }) {
        SheetTitle(c.displayName)
        SheetRow(stringResource(R.string.contacts_share_vcf), { menu = false; vm?.share(listOf(index)) }, icon = FilesIcons.Share)
        SheetRow(stringResource(R.string.contacts_show_qr), { menu = false; vm?.openQr(index) }, icon = FilesIcons.Qr)
    }
}

@Composable
private fun QuickAction(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(colors.surfaceHigh).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { FilesIcon(icon, null, Modifier.size(22.dp), tint = colors.textPrimary.copy(alpha = if (enabled) 1f else 0.35f)) }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary.copy(alpha = if (enabled) 1f else 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ImportSheet(req: ImportRequest, vm: ContactsViewModel?) {
    val colors = FilesTheme.colors
    FilesBottomSheet({ vm?.dismissSheet() }) {
        SheetTitle(pluralStringResource(R.plurals.contacts_import_n, req.indices.size, req.indices.size))
        req.accounts.forEach { a ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(if (a == req.target) colors.surfaceHigh else Color.Transparent)
                    .clickable(role = Role.RadioButton) { vm?.setTarget(a) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilesIcon(if (a.isLocal) FilesIcons.Person else FilesIcons.Mail, null, Modifier.size(24.dp), tint = colors.textSecondary)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (a.isLocal) stringResource(R.string.contacts_save_phone) else stringResource(R.string.contacts_save_google, a.name.orEmpty()),
                        style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Text(stringResource(if (a.isLocal) R.string.contacts_save_phone_sub else R.string.contacts_save_google_sub), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    if (a == req.target) FilesIcon(FilesIcons.Check, null, Modifier.size(20.dp), tint = colors.brand)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        if (req.indices.size > 1) {
            Text(stringResource(R.string.contacts_if_exists), Modifier.padding(start = 4.dp, top = 16.dp, bottom = 10.dp), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip(stringResource(R.string.contacts_skip), req.conflict == Conflict.Skip) { vm?.setConflict(Conflict.Skip) }
                ChoiceChip(stringResource(R.string.contacts_merge), req.conflict == Conflict.Merge) { vm?.setConflict(Conflict.Merge) }
                ChoiceChip(stringResource(R.string.contacts_keep_both), req.conflict == Conflict.KeepBoth) { vm?.setConflict(Conflict.KeepBoth) }
            }
        }
        Spacer(Modifier.height(24.dp))
        FilesPrimaryButton(stringResource(R.string.contacts_import), { vm?.startImport() })
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ResultPage(r: ImportResult, onOpenContactsApp: () -> Unit, onDone: () -> Unit) {
    val colors = FilesTheme.colors
    val anyOk = r.imported + r.merged > 0
    Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        FilesHero(
            if (anyOk || r.failed == 0) FilesIcons.Done else FilesIcons.Error,
            stringResource(if (anyOk || r.failed == 0) R.string.contacts_done_title else R.string.contacts_failed_title),
            if (r.target.isLocal) stringResource(R.string.contacts_done_body_phone) else stringResource(R.string.contacts_done_body_account, r.target.name.orEmpty()),
        )
        Spacer(Modifier.height(40.dp))
        listOf(R.string.contacts_r_imported to r.imported, R.string.contacts_r_merged to r.merged, R.string.contacts_r_skipped to r.skipped, R.string.contacts_r_failed to r.failed).forEach { (label, n) ->
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
                Text(n.toString(), style = MaterialTheme.typography.titleMedium, color = if (label == R.string.contacts_r_failed && n > 0) colors.danger else colors.textPrimary)
            }
        }
        Spacer(Modifier.weight(0.6f))
        FilesPrimaryButton(stringResource(R.string.contacts_open_app), onOpenContactsApp, Modifier.padding(horizontal = 36.dp))
        Spacer(Modifier.height(12.dp))
        FilesSecondaryButton(stringResource(R.string.contacts_done), onDone, Modifier.padding(horizontal = 36.dp))
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PermissionPage(name: String, onBack: () -> Unit, onAllow: () -> Unit, onViewOnly: () -> Unit) {
    HeroPage(name, onBack, FilesIcons.Contacts, stringResource(R.string.contacts_perm_title), stringResource(R.string.contacts_perm_body),
        stringResource(R.string.contacts_perm_allow) to onAllow, stringResource(R.string.contacts_perm_view_only) to onViewOnly)
}

@Composable
private fun CorruptPage(state: ContactsUiState, onBack: () -> Unit, onViewAsText: () -> Unit, onShowReadable: () -> Unit) {
    val body = if (state.contacts.isEmpty()) stringResource(R.string.contacts_corrupt_body_none)
        else stringResource(R.string.contacts_corrupt_body, state.contacts.size, state.totalEntries)
    HeroPage(
        state.name, onBack, FilesIcons.Error, stringResource(R.string.contacts_corrupt_title), body,
        if (state.contacts.isNotEmpty()) stringResource(R.string.contacts_show_readable) to onShowReadable else stringResource(R.string.contacts_view_text) to onViewAsText,
        if (state.contacts.isNotEmpty()) stringResource(R.string.contacts_view_text) to onViewAsText else null,
    )
}

@Composable
private fun HeroPage(title: String, onBack: () -> Unit, icon: Int, heading: String, body: String, primary: Pair<String, () -> Unit>, secondary: Pair<String, () -> Unit>?) {
    Column(Modifier.fillMaxSize()) {
        FilesTopBar(title, onBack, stringResource(R.string.contacts_back))
        Column(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().padding(horizontal = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            FilesHero(icon, heading, body)
            Spacer(Modifier.weight(1f))
            FilesPrimaryButton(primary.first, primary.second)
            if (secondary != null) { Spacer(Modifier.height(12.dp)); FilesSecondaryButton(secondary.first, secondary.second) }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun QrPage(c: VContact, onBack: () -> Unit, onSave: (ByteArray) -> Unit, onShareVcf: () -> Unit) {
    val colors = FilesTheme.colors
    val bitmap: Bitmap? = remember(c) { runCatching { qrBitmap(qrPayload(c), 720) }.getOrNull() }
    Column(Modifier.fillMaxSize()) {
        FilesTopBar(c.displayName, onBack, stringResource(R.string.contacts_back))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(32.dp))
            Column(
                Modifier.widthIn(max = 260.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (bitmap != null) Image(bitmap.toImage(), stringResource(R.string.contacts_qr_desc, c.displayName), Modifier.fillMaxWidth().aspectRatio(1f), filterQuality = FilterQuality.None)
                else Text(stringResource(R.string.contacts_qr_too_big), Modifier.padding(vertical = 48.dp), color = Color(0xFF444444), textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(c.displayName, style = MaterialTheme.typography.titleSmall, color = Color(0xFF0A0A0A), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.contacts_qr_hint), Modifier.widthIn(max = 260.dp), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp)) {
            FilesPrimaryButton(stringResource(R.string.contacts_save_qr), {
                bitmap?.let { b -> onSave(ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()) }
            }, enabled = bitmap != null)
            Spacer(Modifier.height(12.dp))
            FilesSecondaryButton(stringResource(R.string.contacts_share_vcf), onShareVcf)
        }
    }
}
