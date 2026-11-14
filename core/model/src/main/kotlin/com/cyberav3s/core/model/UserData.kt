package com.cyberav3s.core.model

enum class ThemeMode { System, Light, Dark }

enum class CodeTheme { FilesDark, HighContrast, Mono }
enum class ReaderTheme { Dark, Sepia, Light }
enum class ReaderFont { Sans, Serif, Mono }

enum class Toggle { ShowExtensions, ShowThumbnails, ReduceMotion, PlaybackNotification, FileOpNotifications, StorageWarnings }

data class UserData(
    val onboardingCompleted: Boolean = false,
    val coachMarkShown: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.System,
    val showHidden: Boolean = false,
    val defaultSort: SortOrder = SortOrder(),
    val viewMode: ViewMode = ViewMode.List,
    val foldersFirst: Boolean = true,
    val trashRetentionDays: Int = 30,
    val notificationsEnabled: Boolean = true,
    val playbackNotification: Boolean = true,
    val storageWarnings: Boolean = true,
    val showExtensions: Boolean = true,
    val showThumbnails: Boolean = true,
    val reduceMotion: Boolean = false,
    val codeFontSize: Int = 13,
    val codeTheme: CodeTheme = CodeTheme.FilesDark,
    val codeWrap: Boolean = false,
    val codeLineNumbers: Boolean = true,
    val codeIndentGuides: Boolean = true,
    val readerFontSize: Int = 16,
    val readerTheme: ReaderTheme = ReaderTheme.Dark,
    val readerFont: ReaderFont = ReaderFont.Sans,
)
