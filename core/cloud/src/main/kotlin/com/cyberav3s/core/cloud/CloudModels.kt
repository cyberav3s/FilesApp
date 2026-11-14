package com.cyberav3s.core.cloud

data class CloudAccount(val email: String, val displayName: String?, val photoUrl: String?)

data class DriveItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val modifiedMillis: Long,
    val thumbnailUrl: String? = null,
    /** False when the owner turned off downloading, printing and copying. */
    val canDownload: Boolean = true,
    /** Needed for some older link-shared files; sent as X-Goog-Drive-Resource-Keys. */
    val resourceKey: String? = null,
    /** Direct export URLs; unlike the export endpoint they also work for Google files over 10 MB. */
    val exportLinks: Map<String, String> = emptyMap(),
) {
    val isFolder: Boolean get() = mimeType == FOLDER_MIME
    val export: DriveExport? get() = DriveExport.forMime(mimeType)
    val isGoogleType: Boolean get() = mimeType.startsWith(GOOGLE_APPS_PREFIX) && !isFolder
    val isUnsupportedGoogleType: Boolean get() = isGoogleType && export == null
    val localName: String get() = export?.let { if (name.endsWith(".${it.extension}", true)) name else "$name.${it.extension}" } ?: name

    /** Google-native files have no byte size; this names the file type instead (product names, not translated). */
    val googleTypeLabel: String? get() = if (!isGoogleType) null else when (mimeType.removePrefix(GOOGLE_APPS_PREFIX)) {
        "document" -> "Google Docs"
        "spreadsheet" -> "Google Sheets"
        "presentation" -> "Google Slides"
        "drawing" -> "Google Drawings"
        "form" -> "Google Forms"
        "site" -> "Google Sites"
        "map" -> "Google My Maps"
        "jam" -> "Jamboard"
        "script" -> "Apps Script"
        "shortcut" -> "Shortcut"
        else -> "Google file"
    }

    companion object {
        const val FOLDER_MIME = "application/vnd.google-apps.folder"
        const val SHORTCUT_MIME = "application/vnd.google-apps.shortcut"
        const val GOOGLE_APPS_PREFIX = "application/vnd.google-apps."
    }
}

enum class DriveExport(val googleMime: String, val exportMime: String, val extension: String) {
    Doc("application/vnd.google-apps.document", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    Sheet("application/vnd.google-apps.spreadsheet", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"),
    Slides("application/vnd.google-apps.presentation", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "pptx"),
    Drawing("application/vnd.google-apps.drawing", "application/pdf", "pdf"),
    Jam("application/vnd.google-apps.jam", "application/pdf", "pdf"),
    Script("application/vnd.google-apps.script", "application/vnd.google-apps.script+json", "json"),
    ;
    companion object { fun forMime(mime: String) = entries.firstOrNull { it.googleMime == mime } }
}

object DriveRoots {
    const val MY_DRIVE = "root"
    const val SHARED_WITH_ME = "sharedWithMe"
}

data class DriveQuota(val usedBytes: Long, val limitBytes: Long?)

sealed class DriveException(message: String, cause: Throwable? = null) : java.io.IOException(message, cause) {
    class NotConnected : DriveException("Google Drive isn't connected")
    class NeedsConsent(val pendingIntent: android.app.PendingIntent) : DriveException("Consent required")
    class NotConfigured : DriveException("Google sign-in isn't configured in this build")
    /** Google rejected the app's OAuth setup (DEVELOPER_ERROR): package name / SHA-1 / Drive API not registered. */
    class Misconfigured(cause: Throwable? = null) : DriveException("Google OAuth client isn't set up for this app", cause)
    class Cancelled : DriveException("Sign-in cancelled")
    class Offline(cause: Throwable? = null) : DriveException("Offline", cause)
    class QuotaExceeded : DriveException("Google Drive storage is full")
    class PermissionDenied : DriveException("No permission")
    class NotFound : DriveException("Not found")
    class RateLimited : DriveException("Too many requests")
    /** The owner disabled downloading for this file. */
    class DownloadBlocked : DriveException("Downloading is turned off for this file")
    /** Forms, Sites, My Maps and similar Google files have no downloadable form. */
    class CantDownload(val label: String) : DriveException("$label files can't be downloaded")
    /** Google flagged the file as malware/abuse; downloading needs an explicit acknowledgement. */
    class AbuseFlagged : DriveException("File flagged by Google")
    class Failed(message: String, cause: Throwable? = null) : DriveException(message, cause)
}

data class DriveProgress(val index: Int, val total: Int, val name: String, val bytesDone: Long, val bytesTotal: Long) {
    val fraction: Float get() = if (total == 0) 0f else ((index + if (bytesTotal > 0) bytesDone.toFloat() / bytesTotal else 0f) / total).coerceIn(0f, 1f)
}

data class DriveTransferResult(val done: Int, val failed: Int, val firstError: DriveException? = null)
