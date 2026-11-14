package com.cyberav3s.feature.contacts.impl

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.docs.VCard
import com.cyberav3s.core.docs.VCardVersion
import com.cyberav3s.core.docs.VContact
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val AvatarColors = listOf(0xFF2563EB, 0xFF9333EA, 0xFFD97706, 0xFF16A34A, 0xFF0D9488, 0xFFDC2626, 0xFF65A30D, 0xFFDB2777).map(::Color)

internal fun avatarColor(name: String) = AvatarColors[(name.hashCode() and 0x7fffffff) % AvatarColors.size]

@Composable
internal fun ContactAvatar(contact: VContact, size: Dp, modifier: Modifier = Modifier) {
    val photo = remember(contact.photo) { contact.photo?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() } }
    Box(modifier.size(size).clip(CircleShape).background(avatarColor(contact.displayName)), contentAlignment = Alignment.Center) {
        if (photo != null) Image(photo, null, Modifier.size(size), contentScale = ContentScale.Crop)
        else Text(contact.initials, color = Color(0xFF0A0A0A), fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.34f).sp)
    }
}

@Composable
internal fun ContactRow(
    contact: VContact,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = FilesTheme.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(12.dp))
            .background(if (selected == true) colors.surface else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, role = if (selected != null) Role.Checkbox else Role.Button)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactAvatar(contact, 48.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(contact.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = contact.phones.firstOrNull()?.value ?: contact.emails.firstOrNull()?.value ?: contact.organization
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        if (selected == null) FilesIcon(FilesIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.textTertiary)
        else CheckBox(selected)
    }
}

@Composable
internal fun CheckBox(checked: Boolean) {
    val colors = FilesTheme.colors
    Box(
        Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(if (checked) colors.brand else Color.Transparent)
            .border(2.dp, if (checked) colors.brand else colors.textTertiary, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) { if (checked) FilesIcon(FilesIcons.Check, null, Modifier.size(16.dp), tint = colors.onBrand) }
}

@Composable
internal fun PillBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val colors = FilesTheme.colors
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(colors.surface).border(1.dp, colors.border, RoundedCornerShape(32.dp)).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
internal fun RowScope.PillItem(icon: Int, label: String, onClick: () -> Unit, primary: Boolean = false, enabled: Boolean = true) {
    val colors = FilesTheme.colors
    Row(
        Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape).background(if (primary) colors.brand else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (primary) colors.onBrand else colors.textPrimary
        FilesIcon(icon, null, Modifier.size(20.dp), tint = tint.copy(alpha = if (enabled) 1f else 0.4f))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = tint.copy(alpha = if (enabled) 1f else 0.4f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    Row(
        Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(8.dp)).background(if (selected) colors.surfaceHigh else colors.chip)
            .border(1.dp, if (selected) colors.brand else colors.border, RoundedCornerShape(8.dp))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) colors.textPrimary else colors.textSecondary, maxLines = 1)
        if (selected) {
            Spacer(Modifier.width(6.dp))
            FilesIcon(FilesIcons.Check, null, Modifier.size(16.dp), tint = colors.brand)
        }
    }
}

@Composable
internal fun FieldRow(icon: Int, value: String, label: String, onClick: (() -> Unit)? = null) {
    val colors = FilesTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 59.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesIcon(icon, null, Modifier.size(22.dp), tint = colors.textSecondary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(value, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Spacer(Modifier.height(3.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
        }
    }
}

@Composable
internal fun typeLabel(type: String): String = when (type) {
    "mobile" -> stringResource(R.string.contacts_type_mobile)
    "home" -> stringResource(R.string.contacts_type_home)
    "work" -> stringResource(R.string.contacts_type_work)
    "fax" -> stringResource(R.string.contacts_type_fax)
    "main" -> stringResource(R.string.contacts_type_main)
    "other" -> stringResource(R.string.contacts_type_other)
    else -> type.replaceFirstChar { it.uppercase() }
}

internal fun formatBirthday(c: VContact): String? {
    val (y, m, d) = c.birthdayParts() ?: return c.birthday
    return runCatching {
        if (y != null) LocalDate.of(y, m, d).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
        else MonthDay.of(m, d).format(DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "dMMMM"), java.util.Locale.getDefault()))
    }.getOrDefault(c.birthday)
}

internal fun qrPayload(c: VContact): String {
    var card = c.copy(photo = null)
    var text = VCard.write(listOf(card), VCardVersion.V30)
    if (text.length > 1200) { card = card.copy(note = null, addresses = emptyList(), urls = emptyList()); text = VCard.write(listOf(card), VCardVersion.V30) }
    return text
}

internal fun qrBitmap(text: String, sizePx: Int): Bitmap {
    val matrix = QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, sizePx, sizePx,
        mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8"),
    )
    val pixels = IntArray(matrix.width * matrix.height) { i -> if (matrix.get(i % matrix.width, i / matrix.width)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}

internal fun Bitmap.toImage(): ImageBitmap = asImageBitmap()
