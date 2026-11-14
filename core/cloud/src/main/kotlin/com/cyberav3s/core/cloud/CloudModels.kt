package com.cyberav3s.core.cloud

data class CloudAccount(val email: String, val displayName: String?, val photoUrl: String?)

data class DriveItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val modifiedMillis: Long,
    val thumbnailUrl: String? = null,
) {
    val isFolder: Boolean get() = mimeType == FOLDER_MIME
    val export: DriveExport? get() = DriveExport.forMime(mimeType)
    val isUnsupportedGoogleType: Boolean get() = mimeType.startsWith(GOOGLE_APPS_PREFIX) && !isFolder && export == null
    val localName: String get() = export?.let { if (name.endsWith(".${it.extension}", true)) name else "$name.${it.extension}" } ?: name

    companion object {
        const val FOLDER_MIME = "application/vnd.google-apps.folder"
        const val GOOGLE_APPS_PREFIX = "application/vnd.google-apps."
    }
}

enum class DriveExport(val googleMime: String, val exportMime: String, val extension: String) {
    Doc("application/vnd.google-apps.document", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    Sheet("application/vnd.google-apps.spreadsheet", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"),
    Slides("application/vnd.google-apps.presentation", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "pptx"),
    Drawing("application/vnd.google-apps.drawing", "application/pdf", "pdf"),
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
    class Failed(message: String, cause: Throwable? = null) : DriveException(message, cause)
}

data class DriveProgress(val index: Int, val total: Int, val name: String, val bytesDone: Long, val bytesTotal: Long) {
    val fraction: Float get() = if (total == 0) 0f else ((index + if (bytesTotal > 0) bytesDone.toFloat() / bytesTotal else 0f) / total).coerceIn(0f, 1f)
}

data class DriveTransferResult(val done: Int, val failed: Int, val firstError: DriveException? = null)
