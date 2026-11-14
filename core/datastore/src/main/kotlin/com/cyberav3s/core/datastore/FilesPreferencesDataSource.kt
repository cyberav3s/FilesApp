package com.cyberav3s.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cyberav3s.core.model.CodeTheme
import com.cyberav3s.core.model.ReaderFont
import com.cyberav3s.core.model.ReaderTheme
import com.cyberav3s.core.model.SortField
import com.cyberav3s.core.model.SortOrder
import com.cyberav3s.core.model.ThemeMode
import com.cyberav3s.core.model.Toggle
import com.cyberav3s.core.model.ViewMode
import com.cyberav3s.core.model.UserData
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "files_prefs")

@Singleton
class FilesPreferencesDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val onboardingCompleted = booleanPreferencesKey("onboarding_completed")
        val coachMarkShown = booleanPreferencesKey("coach_mark_shown")
        val themeMode = stringPreferencesKey("theme_mode")
        val showHidden = booleanPreferencesKey("show_hidden")
        val sortField = stringPreferencesKey("sort_field")
        val sortAscending = booleanPreferencesKey("sort_ascending")
        val viewMode = stringPreferencesKey("view_mode")
        val foldersFirst = booleanPreferencesKey("folders_first")
        val trashRetentionDays = intPreferencesKey("trash_retention_days")
        val notificationsEnabled = booleanPreferencesKey("notifications_enabled")
        val playbackNotification = booleanPreferencesKey("playback_notification")
        val storageWarnings = booleanPreferencesKey("storage_warnings")
        val showExtensions = booleanPreferencesKey("show_extensions")
        val showThumbnails = booleanPreferencesKey("show_thumbnails")
        val reduceMotion = booleanPreferencesKey("reduce_motion")
        val codeFontSize = intPreferencesKey("code_font_size")
        val codeTheme = stringPreferencesKey("code_theme")
        val codeWrap = booleanPreferencesKey("code_wrap")
        val codeLineNumbers = booleanPreferencesKey("code_line_numbers")
        val codeIndentGuides = booleanPreferencesKey("code_indent_guides")
        val readerFontSize = intPreferencesKey("reader_font_size")
        val readerTheme = stringPreferencesKey("reader_theme")
        val readerFont = stringPreferencesKey("reader_font")
    }

    val userData: Flow<UserData> = context.dataStore.data.map { prefs ->
        UserData(
            onboardingCompleted = prefs[Keys.onboardingCompleted] ?: false,
            coachMarkShown = prefs[Keys.coachMarkShown] ?: false,
            themeMode = prefs[Keys.themeMode]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.System,
            showHidden = prefs[Keys.showHidden] ?: false,
            defaultSort = SortOrder(
                field = prefs[Keys.sortField]?.let { runCatching { SortField.valueOf(it) }.getOrNull() } ?: SortField.Name,
                ascending = prefs[Keys.sortAscending] ?: true,
            ),
            viewMode = prefs[Keys.viewMode]?.let { runCatching { ViewMode.valueOf(it) }.getOrNull() } ?: ViewMode.List,
            foldersFirst = prefs[Keys.foldersFirst] ?: true,
            trashRetentionDays = prefs[Keys.trashRetentionDays] ?: 30,
            notificationsEnabled = prefs[Keys.notificationsEnabled] ?: true,
            playbackNotification = prefs[Keys.playbackNotification] ?: true,
            storageWarnings = prefs[Keys.storageWarnings] ?: true,
            showExtensions = prefs[Keys.showExtensions] ?: true,
            showThumbnails = prefs[Keys.showThumbnails] ?: true,
            reduceMotion = prefs[Keys.reduceMotion] ?: false,
            codeFontSize = prefs[Keys.codeFontSize] ?: 13,
            codeTheme = prefs[Keys.codeTheme]?.let { runCatching { CodeTheme.valueOf(it) }.getOrNull() } ?: CodeTheme.FilesDark,
            codeWrap = prefs[Keys.codeWrap] ?: false,
            codeLineNumbers = prefs[Keys.codeLineNumbers] ?: true,
            codeIndentGuides = prefs[Keys.codeIndentGuides] ?: true,
            readerFontSize = prefs[Keys.readerFontSize] ?: 16,
            readerTheme = prefs[Keys.readerTheme]?.let { runCatching { ReaderTheme.valueOf(it) }.getOrNull() } ?: ReaderTheme.Dark,
            readerFont = prefs[Keys.readerFont]?.let { runCatching { ReaderFont.valueOf(it) }.getOrNull() } ?: ReaderFont.Sans,
        )
    }

    suspend fun setOnboardingCompleted(value: Boolean) = context.dataStore.edit { it[Keys.onboardingCompleted] = value }
    suspend fun setCoachMarkShown(value: Boolean) = context.dataStore.edit { it[Keys.coachMarkShown] = value }
    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.themeMode] = mode.name }

    suspend fun setShowHidden(value: Boolean) = context.dataStore.edit { it[Keys.showHidden] = value }
    suspend fun setDefaultSort(sort: SortOrder) = context.dataStore.edit {
        it[Keys.sortField] = sort.field.name
        it[Keys.sortAscending] = sort.ascending
    }
    suspend fun setViewMode(mode: ViewMode) = context.dataStore.edit { it[Keys.viewMode] = mode.name }
    suspend fun setFoldersFirst(value: Boolean) = context.dataStore.edit { it[Keys.foldersFirst] = value }
    suspend fun setTrashRetentionDays(days: Int) = context.dataStore.edit { it[Keys.trashRetentionDays] = days }
    suspend fun setNotificationsEnabled(value: Boolean) = context.dataStore.edit { it[Keys.notificationsEnabled] = value }
    suspend fun setToggle(toggle: Toggle, value: Boolean) = context.dataStore.edit {
        it[
            when (toggle) {
                Toggle.ShowExtensions -> Keys.showExtensions
                Toggle.ShowThumbnails -> Keys.showThumbnails
                Toggle.ReduceMotion -> Keys.reduceMotion
                Toggle.PlaybackNotification -> Keys.playbackNotification
                Toggle.FileOpNotifications -> Keys.notificationsEnabled
                Toggle.StorageWarnings -> Keys.storageWarnings
            }
        ] = value
    }

    suspend fun setCodeDisplay(size: Int, theme: CodeTheme, wrap: Boolean, lineNumbers: Boolean, guides: Boolean) = context.dataStore.edit {
        it[Keys.codeFontSize] = size; it[Keys.codeTheme] = theme.name; it[Keys.codeWrap] = wrap
        it[Keys.codeLineNumbers] = lineNumbers; it[Keys.codeIndentGuides] = guides
    }
    suspend fun setReaderDisplay(size: Int, theme: ReaderTheme, font: ReaderFont) = context.dataStore.edit {
        it[Keys.readerFontSize] = size; it[Keys.readerTheme] = theme.name; it[Keys.readerFont] = font.name
    }
}
