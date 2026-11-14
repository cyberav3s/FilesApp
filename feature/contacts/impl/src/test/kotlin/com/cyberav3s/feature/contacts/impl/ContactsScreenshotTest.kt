package com.cyberav3s.feature.contacts.impl

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cyberav3s.core.designsystem.theme.FilesAppTheme
import com.cyberav3s.core.docs.Labeled
import com.cyberav3s.core.docs.VCardVersion
import com.cyberav3s.core.docs.VContact
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w375dp-h812dp-xxhdpi")
class ContactsScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val people = listOf(
        VContact("Aarav Mehta", phones = listOf(Labeled("+91 98290 11234", "mobile")), emails = listOf(Labeled("aarav@burge.studio", "work")),
            addresses = listOf(Labeled("12 Ratanada, Jodhpur 342001", "home")), organization = "Burge Studio", title = "Designer",
            birthday = "1996-03-14", note = "Met at design week"),
        VContact("Isha Rao", phones = listOf(Labeled("+91 99280 44120", "mobile"))),
        VContact("Kabir Shah", phones = listOf(Labeled("+91 94140 55901", "mobile"))),
        VContact("Meera Nair", phones = listOf(Labeled("+91 98765 43210", "mobile"))),
        VContact("Rohan Das", phones = listOf(Labeled("+91 90010 22347", "mobile"))),
        VContact("Sana Khan", phones = listOf(Labeled("+91 99999 12121", "mobile"))),
        VContact("Tara Joshi", phones = listOf(Labeled("+91 97830 66554", "mobile"))),
    )
    private val base = ContactsUiState(name = "contacts.vcf", path = "/sdcard/Download/contacts.vcf", loading = false, contacts = people, version = VCardVersion.V30)
    private val phone = ContactAccount(null, null)

    @Test fun k1List() = shot("contacts_k1_list", base)
    @Test fun k1ListLight() = shot("contacts_k1_list_light", base, dark = false)
    @Test fun k2Detail() = shot("contacts_k2_detail", base.copy(detail = 0))
    @Test fun k3Selection() = shot("contacts_k3_selection", base.copy(selection = setOf(0, 1, 2)))
    @Test fun k5Progress() = shot("contacts_k5_progress", base.copy(progress = ImportProgress(12, 24, "Kabir Shah")))
    @Test fun k6Result() = shot("contacts_k6_result", base.copy(result = ImportResult(21, 2, 1, 0, phone)))
    @Test fun k7Permission() = shot("contacts_k7_permission", base.copy(permissionFor = listOf(0)))
    @Test fun k9Qr() = shot("contacts_k9_qr", base.copy(detail = 0, qr = 0))
    @Test fun k10Corrupt() = shot("contacts_k10_corrupt", base.copy(name = "broken.vcf", contacts = people.take(3), broken = 21))
    @Test fun k8Export() {
        val state = ExportUiState(loading = false, hasPermission = true, contacts = people.mapIndexed { i, c -> PhoneContact(i.toLong(), i.toLong(), c) }, selection = setOf(0, 1, 2))
        compose.setContent { FilesAppTheme(darkTheme = true) { ContactsExportScreen(state, vm = null, onBack = {}, onRequestPermission = {}) } }
        compose.onRoot().captureRoboImage("src/test/screenshots/contacts_k8_export.png")
    }

    private fun shot(name: String, state: ContactsUiState, dark: Boolean = true) {
        compose.setContent {
            FilesAppTheme(darkTheme = dark) { ContactsScreen(state, vm = null, onBack = {}, onAllowAccess = {}, onViewAsText = {}, onExportPhoneContacts = {}, onOpenContactsApp = {}, onIntent = {}) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
