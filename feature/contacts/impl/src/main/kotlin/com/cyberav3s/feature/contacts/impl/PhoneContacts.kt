package com.cyberav3s.feature.contacts.impl

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import com.cyberav3s.core.docs.Labeled
import com.cyberav3s.core.docs.VContact
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import com.cyberav3s.core.docs.StructuredName as VName

data class ContactAccount(val name: String?, val type: String?) {
    val isLocal: Boolean get() = name == null
}

data class PhoneContact(val contactId: Long, val rawContactId: Long, val contact: VContact)

@Singleton
class PhoneContacts @Inject constructor(@ApplicationContext private val context: Context) {
    private val resolver: ContentResolver get() = context.contentResolver

    fun googleAccounts(): List<ContactAccount> {
        val out = LinkedHashSet<ContactAccount>()
        resolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE), "${RawContacts.ACCOUNT_TYPE}=? AND ${RawContacts.DELETED}=0", arrayOf("com.google"), null)?.use { c ->
            while (c.moveToNext()) c.getString(0)?.let { out += ContactAccount(it, c.getString(1)) }
        }
        return out.toList()
    }

    fun all(withPhotos: Boolean = false): List<PhoneContact> {
        class Acc(val raw: Long) {
            var name = ""; var structured: VName? = null; val phones = ArrayList<Labeled>(); val emails = ArrayList<Labeled>(); val adrs = ArrayList<Labeled>()
            var org: String? = null; var title: String? = null; var bday: String? = null; var note: String? = null; val urls = ArrayList<String>(); var photo: ByteArray? = null
        }
        val byContact = LinkedHashMap<Long, Acc>()
        val proj = arrayOf(Data.CONTACT_ID, Data.RAW_CONTACT_ID, Data.MIMETYPE, Data.DISPLAY_NAME, "data1", "data2", "data3", "data4", "data5", "data6", Data.DATA15)
        resolver.query(Data.CONTENT_URI, proj, null, null, "${Data.DISPLAY_NAME} COLLATE NOCASE")?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val a = byContact.getOrPut(id) { Acc(c.getLong(1)) }
                if (a.name.isEmpty()) a.name = c.getString(3).orEmpty()
                val d1 = c.getString(4); val type = c.getInt(5); val label = c.getString(6)
                when (c.getString(2)) {
                    StructuredName.CONTENT_ITEM_TYPE -> a.structured = VName(family = c.getString(6).orEmpty(), given = c.getString(5).orEmpty(), middle = c.getString(8).orEmpty(), prefix = c.getString(7).orEmpty(), suffix = c.getString(9).orEmpty())
                    Phone.CONTENT_ITEM_TYPE -> d1?.let { a.phones += Labeled(it, phoneLabel(type, label)) }
                    Email.CONTENT_ITEM_TYPE -> d1?.let { a.emails += Labeled(it, placeLabel(type, label)) }
                    StructuredPostal.CONTENT_ITEM_TYPE -> d1?.let { a.adrs += Labeled(it.replace('\n', ' '), placeLabel(type, label)) }
                    Organization.CONTENT_ITEM_TYPE -> { a.org = d1 ?: a.org; a.title = c.getString(7) ?: a.title }
                    Event.CONTENT_ITEM_TYPE -> if (type == Event.TYPE_BIRTHDAY) a.bday = d1
                    Note.CONTENT_ITEM_TYPE -> a.note = d1?.ifBlank { null } ?: a.note
                    Website.CONTENT_ITEM_TYPE -> d1?.let(a.urls::add)
                    Photo.CONTENT_ITEM_TYPE -> if (withPhotos) a.photo = c.getBlob(10) ?: a.photo
                }
            }
        }
        return byContact.map { (id, a) ->
            PhoneContact(id, a.raw, VContact(a.name, a.structured, a.phones.distinctBy { VContact.normalizePhone(it.value) }, a.emails, a.adrs, a.org, a.title, a.bday, a.note, a.urls, a.photo))
        }.filter { it.contact.displayName.isNotBlank() }
    }

    fun insert(c: VContact, account: ContactAccount): Boolean {
        val ops = ArrayList<ContentProviderOperation>()
        ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
            .withValue(RawContacts.ACCOUNT_TYPE, account.type).withValue(RawContacts.ACCOUNT_NAME, account.name).build()
        dataOps(c, rawIndex = 0, rawId = null, ops = ops, includeName = true)
        return apply(ops)
    }

    fun merge(existing: PhoneContact, incoming: VContact): Boolean {
        val e = existing.contact
        val known = e.phones.map { VContact.normalizePhone(it.value) }.toSet()
        val knownMail = e.emails.map { it.value.lowercase() }.toSet()
        val delta = VContact(
            formattedName = "",
            phones = incoming.phones.filter { VContact.normalizePhone(it.value) !in known },
            emails = incoming.emails.filter { it.value.lowercase() !in knownMail },
            addresses = incoming.addresses.filter { a -> e.addresses.none { it.value.equals(a.value, true) } },
            organization = incoming.organization.takeIf { e.organization == null },
            title = incoming.title.takeIf { e.organization == null },
            birthday = incoming.birthday.takeIf { e.birthday == null },
            note = incoming.note.takeIf { e.note == null },
            urls = incoming.urls - e.urls.toSet(),
            photo = incoming.photo,
        )
        val ops = ArrayList<ContentProviderOperation>()
        dataOps(delta, rawIndex = -1, rawId = existing.rawContactId, ops = ops, includeName = false, includePhoto = e.photo == null)
        return ops.isEmpty() || apply(ops)
    }

    private fun apply(ops: ArrayList<ContentProviderOperation>) =
        runCatching { resolver.applyBatch(ContactsContract.AUTHORITY, ops).isNotEmpty() }.getOrDefault(false)

    private fun dataOps(c: VContact, rawIndex: Int, rawId: Long?, ops: MutableList<ContentProviderOperation>, includeName: Boolean, includePhoto: Boolean = true) {
        fun row(mime: String) = ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
            if (rawId != null) withValue(Data.RAW_CONTACT_ID, rawId) else withValueBackReference(Data.RAW_CONTACT_ID, rawIndex)
        }.withValue(Data.MIMETYPE, mime)
        if (includeName) {
            val n = c.name
            ops += row(StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, c.displayName).apply {
                if (n != null) withValue(StructuredName.GIVEN_NAME, n.given).withValue(StructuredName.FAMILY_NAME, n.family)
                    .withValue(StructuredName.MIDDLE_NAME, n.middle).withValue(StructuredName.PREFIX, n.prefix).withValue(StructuredName.SUFFIX, n.suffix)
            }.build()
        }
        c.phones.forEach { p -> ops += row(Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, p.value).typed(phoneType(p.type), p.type).build() }
        c.emails.forEach { e -> ops += row(Email.CONTENT_ITEM_TYPE).withValue(Email.ADDRESS, e.value).typed(placeType(e.type, Email.TYPE_HOME, Email.TYPE_WORK, Email.TYPE_OTHER), e.type).build() }
        c.addresses.forEach { a -> ops += row(StructuredPostal.CONTENT_ITEM_TYPE).withValue(StructuredPostal.FORMATTED_ADDRESS, a.value).typed(placeType(a.type, StructuredPostal.TYPE_HOME, StructuredPostal.TYPE_WORK, StructuredPostal.TYPE_OTHER), a.type).build() }
        if (c.organization != null || c.title != null) ops += row(Organization.CONTENT_ITEM_TYPE).withValue(Organization.COMPANY, c.organization).withValue(Organization.TITLE, c.title).build()
        c.birthday?.let { ops += row(Event.CONTENT_ITEM_TYPE).withValue(Event.START_DATE, it).withValue(Event.TYPE, Event.TYPE_BIRTHDAY).build() }
        c.note?.let { ops += row(Note.CONTENT_ITEM_TYPE).withValue(Note.NOTE, it).build() }
        c.urls.forEach { u -> ops += row(Website.CONTENT_ITEM_TYPE).withValue(Website.URL, u).withValue(Website.TYPE, Website.TYPE_OTHER).build() }
        if (includePhoto) c.photo?.takeIf { it.size < 900_000 }?.let { ops += row(Photo.CONTENT_ITEM_TYPE).withValue(Photo.PHOTO, it).build() }
    }

    private fun ContentProviderOperation.Builder.typed(type: Int, label: String) =
        withValue("data2", type).apply { if (type == 0) withValue("data3", label) }

    private fun phoneType(t: String) = when (t) {
        "mobile" -> Phone.TYPE_MOBILE; "home" -> Phone.TYPE_HOME; "work" -> Phone.TYPE_WORK; "fax" -> Phone.TYPE_FAX_WORK
        "pager" -> Phone.TYPE_PAGER; "main" -> Phone.TYPE_MAIN; "other" -> Phone.TYPE_OTHER; else -> Phone.TYPE_CUSTOM
    }

    private fun placeType(t: String, home: Int, work: Int, other: Int) = when (t) { "home" -> home; "work" -> work; "other" -> other; else -> 0 }

    private fun phoneLabel(type: Int, label: String?) = when (type) {
        Phone.TYPE_MOBILE -> "mobile"; Phone.TYPE_HOME -> "home"; Phone.TYPE_WORK -> "work"; Phone.TYPE_FAX_WORK, Phone.TYPE_FAX_HOME -> "fax"
        Phone.TYPE_PAGER -> "pager"; Phone.TYPE_MAIN -> "main"; Phone.TYPE_CUSTOM -> label?.lowercase() ?: "other"; else -> "other"
    }

    private fun placeLabel(type: Int, label: String?) = when (type) { 1 -> "home"; 2 -> "work"; 0 -> label?.lowercase() ?: "other"; else -> "other" }
}
