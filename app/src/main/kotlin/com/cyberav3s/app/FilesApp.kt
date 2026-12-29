package com.cyberav3s.app

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import com.cyberav3s.feature.apk.impl.apkScreen
import com.cyberav3s.feature.apk.api.navigateToApk
import com.cyberav3s.core.ui.shareFiles
import com.cyberav3s.core.ui.openWithChooser
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.FilesDialog
import android.os.Environment
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cyberav3s.core.designsystem.component.FilesBottomBar
import com.cyberav3s.core.designsystem.component.NavPillItem
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.feature.browser.api.BrowserRoute
import com.cyberav3s.feature.browser.api.navigateToCategory
import com.cyberav3s.feature.browser.api.navigateToPicker
import com.cyberav3s.feature.browser.impl.pickerScreen
import com.cyberav3s.core.model.BrowserSource
import androidx.compose.runtime.rememberCoroutineScope
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileKind
import com.cyberav3s.feature.image.api.ImageEditRoute
import com.cyberav3s.feature.image.api.ImageViewerRoute
import com.cyberav3s.feature.image.api.navigateToImage
import com.cyberav3s.feature.image.api.navigateToImageEdit
import com.cyberav3s.feature.image.impl.imageEditScreen
import com.cyberav3s.feature.image.impl.imageViewerScreen
import com.cyberav3s.feature.music.api.NowPlayingRoute
import com.cyberav3s.feature.music.api.navigateToNowPlaying
import com.cyberav3s.feature.music.impl.MiniPlayerHost
import com.cyberav3s.feature.music.impl.nowPlayingScreen
import com.cyberav3s.feature.video.api.VideoRoute
import com.cyberav3s.feature.video.api.navigateToVideo
import com.cyberav3s.feature.video.impl.videoScreen
import kotlinx.coroutines.launch
import com.cyberav3s.core.model.ArchiveFormat
import com.cyberav3s.core.model.FileTypes
import com.cyberav3s.feature.archive.api.ArchiveRoute
import com.cyberav3s.feature.archive.api.PICKED_FOLDER_KEY
import com.cyberav3s.feature.archive.api.navigateToArchive
import com.cyberav3s.feature.archive.api.navigateToArchiveFormats
import com.cyberav3s.feature.archive.impl.archiveScreen
import com.cyberav3s.feature.browser.api.PickerKind
import com.cyberav3s.feature.code.api.CodeRoute
import com.cyberav3s.feature.code.api.navigateToCode
import com.cyberav3s.feature.code.impl.codeScreen
import com.cyberav3s.feature.svg.api.navigateToSvg
import com.cyberav3s.feature.scanner.api.navigateToScanner
import com.cyberav3s.feature.scanner.impl.scannerScreen
import com.cyberav3s.feature.contacts.api.navigateToContacts
import com.cyberav3s.feature.contacts.api.navigateToContactsExport
import com.cyberav3s.feature.contacts.impl.contactsExportScreen
import com.cyberav3s.feature.contacts.impl.contactsScreen
import com.cyberav3s.feature.svg.impl.svgScreen
import com.cyberav3s.feature.docs.api.DocumentRoute
import com.cyberav3s.feature.docs.api.DocumentTypes
import com.cyberav3s.feature.docs.api.navigateToDocument
import com.cyberav3s.feature.docs.impl.documentScreen
import com.cyberav3s.feature.clean.api.CleanRoute
import com.cyberav3s.feature.clean.api.navigateToCleanReview
import com.cyberav3s.feature.clean.impl.cleanReviewScreen
import com.cyberav3s.feature.clean.impl.cleanScreen
import com.cyberav3s.feature.storage.api.navigateToOtherStorage
import com.cyberav3s.feature.storage.api.OtherStorageRoute
import com.cyberav3s.feature.network.api.navigateToRemote
import com.cyberav3s.feature.cloud.api.navigateToDrive
import com.cyberav3s.feature.cloud.impl.driveScreen
import com.cyberav3s.feature.network.api.navigateToServerEdit
import com.cyberav3s.feature.network.impl.remoteBrowserScreen
import com.cyberav3s.feature.network.impl.serverEditScreen
import com.cyberav3s.feature.storage.api.navigateToStorage
import com.cyberav3s.feature.storage.impl.otherStorageScreen
import com.cyberav3s.feature.storage.impl.storageScreen
import com.cyberav3s.feature.trash.api.navigateToTrash
import com.cyberav3s.feature.trash.impl.trashScreen
import com.cyberav3s.feature.browser.api.navigateToFolder
import com.cyberav3s.feature.browser.api.navigateToRecents
import com.cyberav3s.feature.browser.api.navigateToStarred
import com.cyberav3s.feature.browser.impl.browserScreen
import com.cyberav3s.feature.home.api.HomeRoute
import com.cyberav3s.feature.home.impl.HomeNavigator
import com.cyberav3s.feature.home.impl.homeScreen
import com.cyberav3s.feature.onboarding.api.OnboardingRoute
import com.cyberav3s.feature.onboarding.impl.onboardingScreen
import com.cyberav3s.feature.search.api.navigateToSearch
import com.cyberav3s.feature.search.impl.searchScreen
import com.cyberav3s.feature.settings.api.navigateToSettings
import com.cyberav3s.feature.settings.impl.settingsScreen
import com.cyberav3s.core.ui.openFileExternally
import com.cyberav3s.core.ui.openTorrentStoreSearch
import java.io.File
import com.cyberav3s.feature.nearby.api.NearbyRoute
import com.cyberav3s.feature.nearby.api.NearbySendRoute
import com.cyberav3s.feature.nearby.api.NearbyTransferRoute
import com.cyberav3s.feature.nearby.api.navigateToNearbySend
import com.cyberav3s.feature.nearby.api.navigateToNearbyTransfer
import com.cyberav3s.feature.nearby.impl.nearbyScreen
import com.cyberav3s.feature.nearby.impl.nearbyTransferScreen
import com.cyberav3s.feature.safe.api.SafeRoute
import com.cyberav3s.feature.safe.api.navigateToSafe
import com.cyberav3s.feature.safe.impl.safeScreen
import androidx.navigation.toRoute
import dev.chrisbanes.haze.hazeSource
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import com.cyberav3s.feature.apk.api.navigateToInstalledApps
import com.cyberav3s.feature.apk.api.navigateToAppDetails
import com.cyberav3s.feature.apk.impl.installedAppsScreen
import com.cyberav3s.feature.apk.impl.appDetailsScreen

internal enum class TopLevel(val route: Any, val routeClasses: List<kotlin.reflect.KClass<*>>, val icon: Int, val label: Int) {
    Home(HomeRoute, listOf(HomeRoute::class), FilesIcons.Home, R.string.tab_home),
    Clean(com.cyberav3s.feature.storage.api.StorageRoute, listOf(com.cyberav3s.feature.storage.api.StorageRoute::class, CleanRoute::class), FilesIcons.StorageClean, R.string.tab_storage_clean),
    Nearby(NearbyRoute, listOf(NearbyRoute::class), FilesIcons.Nearby, R.string.tab_nearby),
}

private val MiniPlayerHeight = 64.dp

private val AMBIGUOUS_TYPES = setOf("ts", "mts", "key", "m", "sub", "obj", "img", "raw", "ai", "db", "bin", "dat", "tmp", "bak", "dl", "download", "crdownload", "part")

private fun resolveType(ext: String, sniffed: String?): String = when {
    sniffed == null -> ext
    ext == "ts" || ext == "mts" -> if (sniffed == "ts") ext else "code"
    ext == "key" -> if (sniffed == "zip") "key" else "pem"
    ext == "ai" -> if (sniffed == "pdf") "pdf" else ext
    ext == "db" -> if (sniffed == "sqlite") "sqlite" else ext
    ext == "img" -> if (sniffed == "iso") "img" else ext
    ext in FileTypes.code && (sniffed == "txt" || sniffed == "json" || sniffed == "xml") -> ext
    else -> sniffed
}

@Composable
fun FilesApp(
    startDestination: Any,
    externalFile: Pair<android.net.Uri, String?>? = null,
    onExternalFileHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val destination = navController.currentBackStackEntryAsState().value?.destination
    val selectedTab = TopLevel.entries.indexOfFirst { t -> t.routeClasses.any { destination?.hasRoute(it) == true } }

    val openFileVm: OpenFileViewModel = hiltViewModel()
    val music by openFileVm.musicState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val isHomeTab = destination?.hasRoute(HomeRoute::class) == true

    var missingFile by remember { mutableStateOf<FileItem?>(null) }
    var noTorrentApp by remember { mutableStateOf(false) }
    var openWith by remember { mutableStateOf<FileItem?>(null) }
    var openingExternal by remember { mutableStateOf(false) }

    fun runOpenWith(item: FileItem, choice: OpenWithChoice) {
        when (choice) {
            OpenWithChoice.TextViewer -> navController.navigateToCode(item.path)
            OpenWithChoice.OtherApps -> if (!context.openWithChooser(item)) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.toast_cannot_open)
            OpenWithChoice.Share -> context.shareFiles(listOf(item.path))
        }
    }

    fun openAs(item: FileItem, type: String) {
        val ext = FileTypes.extensionOf(item.name)
        when {
            type == "code" -> navController.navigateToCode(item.path)
            type == "torrent" -> if (!context.openFileExternally(item)) noTorrentApp = true
            type == "svg" || type == "svgz" -> navController.navigateToSvg(item.path)
            type in FileTypes.contact -> navController.navigateToContacts(item.path)
            type in FileTypes.viewableImage -> navController.navigateToImage(item.path, allImages = navController.currentBackStackEntry?.let { e ->
                e.destination.hasRoute(BrowserRoute::class) && runCatching { e.toRoute<BrowserRoute>() }.getOrNull()
                    ?.let { it.source == com.cyberav3s.core.model.BrowserSource.Category && it.arg == com.cyberav3s.core.model.FileCategory.Images.name } == true
            } == true)
            type in FileTypes.playableVideo -> navController.navigateToVideo(item.path)
            type in FileTypes.playableAudio -> scope.launch { openFileVm.playAudio(item); navController.navigateToNowPlaying() }
            type in FileTypes.archive && ArchiveFormat.forName(item.name) != null -> navController.navigateToArchive(item.path)
            type in FileTypes.apk -> navController.navigateToApk(item.path)
            DocumentTypes.isDocumentLike(type) -> navController.navigateToDocument(item.path, type.takeIf { it != ext })
            type in FileTypes.code || type == "txt" -> navController.navigateToCode(item.path)
            item.kind == FileKind.Other && android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) == null ->
                OpenWithMemory.get(context, item)?.let { runOpenWith(item, it) } ?: run { openWith = item }
            else -> if (!context.openFileExternally(item)) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.toast_cannot_open)
        }
    }

    fun openFile(item: FileItem) {
        val ext = FileTypes.extensionOf(item.name)
        val local = item.path.startsWith("/")
        if (!item.isDirectory && local && !File(item.path).exists()) { missingFile = item; return }
        val ambiguous = ext.isEmpty() || item.kind == FileKind.Other || ext in AMBIGUOUS_TYPES
        if (local && ambiguous) {
            scope.launch {
                val sniffed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.cyberav3s.core.model.FileSniffer.sniff(File(item.path)) }
                openAs(item, resolveType(ext, sniffed))
            }
        } else openAs(item, ext)
    }

    androidx.compose.runtime.LaunchedEffect(externalFile) {
        val (uri, mime) = externalFile ?: return@LaunchedEffect
        openingExternal = true
        val resolved = resolveExternalFile(context, uri, mime)
        openingExternal = false
        onExternalFileHandled()
        if (resolved != null) openFile(resolved)
        else com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.external_open_failed)
    }

    fun switchTab(target: TopLevel) {
        navController.navigate(target.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    fun toast(res: Int) = com.cyberav3s.core.designsystem.component.FilesMessages.show(context, res)
    fun freeUpSpace() {
        switchTab(TopLevel.Clean)
        navController.navigate(CleanRoute) { launchSingleTop = true }
    }
    fun phoneRoot() = Environment.getExternalStorageDirectory().absolutePath

    val homeNavigator = remember(navController) {
        HomeNavigator(
            onCategory = navController::navigateToCategory,
            onAndroidFolder = { navController.navigateToCategory(com.cyberav3s.core.model.FileCategory.Apps) },
            onPhoneStorage = { navController.navigateToFolder(phoneRoot()) },
            onOtherStorage = { navController.navigateToOtherStorage() },
            onStarred = navController::navigateToStarred,
            onSafeFolder = { navController.navigateToSafe() },
            onViewAllRecents = navController::navigateToRecents,
            onFile = ::openFile,
            onSearch = navController::navigateToSearch,
            onSettings = navController::navigateToSettings,
            onNowPlaying = { if (music.hasMedia) navController.navigateToNowPlaying() else toast(R.string.toast_nothing_playing) },
            onScan = { navController.navigateToScanner() },
            onFreeUpSpace = { freeUpSpace() },
            onApps = { navController.navigateToInstalledApps() },
            onTrash = { navController.navigateToTrash() },
            onMenu = { scope.launch { drawerState.open() } },
        )
    }

    val hideMini = listOf(NowPlayingRoute::class, VideoRoute::class, ImageViewerRoute::class, ImageEditRoute::class, OnboardingRoute::class, CodeRoute::class, DocumentRoute::class, ArchiveRoute::class, SafeRoute::class, NearbySendRoute::class, NearbyTransferRoute::class)
        .any { destination?.hasRoute(it) == true }
    val showMini = !hideMini && music.hasMedia
    // Screen bottom actions (selection pill, paste bar, FAB) sit above the mini player on non-tab screens.
    val playerInset = if (showMini && selectedTab < 0) MiniPlayerHeight + 12.dp else 0.dp
    androidx.compose.runtime.SideEffect { com.cyberav3s.core.designsystem.component.BottomOverlays.playerInset = playerInset }
    val actionTop = com.cyberav3s.core.designsystem.component.BottomOverlays.actionTop
    // Snackbars go above whatever is at the bottom: the screen's action if there is one, else the mini player / tab bar.
    val snackPadding =
        if (actionTop > 0.dp) Modifier.padding(bottom = actionTop + 12.dp)
        else Modifier.navigationBarsPadding()
            .padding(bottom = (if (selectedTab >= 0) com.cyberav3s.core.designsystem.component.BottomBarHeight + 12.dp else 16.dp) + (if (showMini) MiniPlayerHeight + 12.dp else 0.dp))
    val hazeState = remember { dev.chrisbanes.haze.HazeState() }
    val glassBackdrop = rememberGlassBackdrop()

    val fullBleed = destination?.hasRoute(VideoRoute::class) == true || destination?.hasRoute(ImageViewerRoute::class) == true
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = isHomeTab,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = FilesTheme.colors.surface,
                drawerContentColor = FilesTheme.colors.textPrimary,
                modifier = Modifier.width(300.dp),
            ) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 16.dp)) {
                    Text(
                        stringResource(R.string.app_name),
                        Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.titleLarge,
                        color = FilesTheme.colors.textPrimary,
                    )
                    Spacer(Modifier.size(8.dp))
                    DrawerActionRow(
                        icon = FilesIcons.Cleaning,
                        tint = FilesTheme.colors.brand,
                        title = stringResource(R.string.drawer_clean_title),
                        subtitle = stringResource(R.string.drawer_clean_body),
                        onClick = { scope.launch { drawerState.close(); freeUpSpace() } },
                    )
                    Spacer(Modifier.size(4.dp))
                    DrawerActionRow(
                        icon = FilesIcons.Delete,
                        tint = FilesTheme.colors.danger,
                        title = stringResource(R.string.drawer_trash_title),
                        subtitle = stringResource(R.string.drawer_trash_body),
                        onClick = { scope.launch { drawerState.close(); navController.navigateToTrash() } },
                    )
                }
            }
        },
    ) {
    Box(
        Modifier.fillMaxSize().background(FilesTheme.colors.bgApp)
            .then(
                if (fullBleed) Modifier
                else Modifier.windowInsetsPadding(
                    androidx.compose.foundation.layout.WindowInsets.safeDrawing.only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal),
                )
            ),
    ) {
        val still = com.cyberav3s.core.ui.LocalFileDisplay.current.reduceMotion
        val navMillis = if (still) 150 else 300
        // While screens cross-fade, the outgoing screen is still on top and would take a quick tap
        // (e.g. back from Images, then tap another category → an image opens). Swallow touches until it's done.
        var navBusy by remember { mutableStateOf(false) }
        val entryId = navController.currentBackStackEntryAsState().value?.id
        androidx.compose.runtime.LaunchedEffect(entryId) {
            if (entryId == null) return@LaunchedEffect
            navBusy = true
            kotlinx.coroutines.delay(navMillis + 60L)
            navBusy = false
        }
        androidx.compose.runtime.CompositionLocalProvider(
            com.cyberav3s.core.ui.LocalBottomOverlayPadding provides if (showMini) MiniPlayerHeight + 12.dp else 0.dp,
            com.cyberav3s.core.designsystem.component.LocalHazeState provides hazeState,
            com.cyberav3s.core.designsystem.component.LocalGlassBackdrop provides glassBackdrop,
        ) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize().hazeSource(state = hazeState).glassBackdrop(glassBackdrop),
            enterTransition = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(navMillis)) },
            exitTransition = { androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(navMillis)) },
        ) {
            onboardingScreen(onFinished = {
                navController.navigate(HomeRoute) { popUpTo(OnboardingRoute) { inclusive = true } }
            })
            homeScreen(homeNavigator)
            browserScreen(
                onBack = { navController.popBackStack() },
                onOpenFolder = navController::navigateToFolder,
                onCrumb = { path ->
                    if (!navController.popBackStack(BrowserRoute(BrowserSource.Directory, path), inclusive = false)) navController.navigateToFolder(path)
                },
                onSearch = navController::navigateToSearch,
                onPickDestination = navController::navigateToPicker,
                onOpenFile = ::openFile,
                onAddToSafe = { paths -> navController.navigateToSafe(paths) },
                onSendNearby = navController::navigateToNearbySend,
            )
            pickerScreen(
                onBack = { navController.popBackStack() },
                onChosen = { path -> navController.previousBackStackEntry?.savedStateHandle?.set(PICKED_FOLDER_KEY, path); navController.popBackStack() },
                onOpenDrive = { navController.popBackStack(); navController.navigateToDrive("root", context.getString(R.string.picker_drive_title)) },
                onOpenServer = { id -> navController.popBackStack(); navController.navigateToRemote(id) },
            )
            searchScreen(onBack = { navController.popBackStack() }, onOpenFile = ::openFile)
            settingsScreen(onBack = { navController.popBackStack() }, onOpenDrive = { navController.navigateToDrive() }, onNavigate = { navController.navigate(it) })
            storageScreen(
                onBack = { navController.popBackStack() },
                onFreeUpSpace = { navController.navigate(CleanRoute) { launchSingleTop = true } },
                onBrowseAll = { navController.navigateToFolder(phoneRoot()) },
                onOpenCategory = navController::navigateToCategory,
            )
            otherStorageScreen(
                onBack = { navController.popBackStack() },
                onOpenVolume = navController::navigateToFolder,
                onAddServer = { navController.navigateToServerEdit() },
                onOpenServer = { id -> navController.navigateToRemote(id) },
                onOpenDrive = { navController.navigateToDrive() },
            )
            driveScreen(
                onBack = { navController.popBackStack() },
                onOpenFolder = { id, title -> navController.navigateToDrive(id, title) },
                onOpenFile = ::openFile,
                onOpenLocalFolder = navController::navigateToFolder,
            )
            serverEditScreen(
                onBack = { navController.popBackStack() },
                onSaved = { id, isNew -> navController.popBackStack(); if (isNew) navController.navigateToRemote(id) },
                onDeleted = { if (!navController.popBackStack(OtherStorageRoute, inclusive = false)) navController.popBackStack() },
            )
            remoteBrowserScreen(
                onBack = { navController.popBackStack() },
                onOpenFolder = { id, path -> navController.navigateToRemote(id, path) },
                onOpenFile = ::openFile,
                onEditServer = { id -> navController.navigateToServerEdit(id) },
                onOpenLocalFolder = navController::navigateToFolder,
            )
            trashScreen(onBack = { navController.popBackStack() })
            cleanScreen(onBack = { navController.popBackStack() }, onReview = navController::navigateToCleanReview)
            cleanReviewScreen(
                onBack = { navController.popBackStack() },
                onReviewDuplicates = { navController.popBackStack(); navController.navigateToCleanReview(com.cyberav3s.core.model.CleanKind.Duplicates) },
            )
            nowPlayingScreen(onCollapse = { navController.popBackStack() }, reduceMotion = still)
            videoScreen(onBack = { navController.popBackStack() })
            imageViewerScreen(onBack = { navController.popBackStack() }, onEdit = navController::navigateToImageEdit)
            imageEditScreen(onBack = { navController.popBackStack() })
            codeScreen(onBack = { navController.popBackStack() })
            svgScreen(onBack = { navController.popBackStack() })
            apkScreen(onBack = { navController.popBackStack() })
            installedAppsScreen(onBack = { navController.popBackStack() }, onOpenApp = { navController.navigateToAppDetails(it) })
            appDetailsScreen(onBack = { navController.popBackStack() })
            contactsScreen(
                onBack = { navController.popBackStack() },
                onViewAsText = { navController.navigateToCode(it) },
                onExportPhoneContacts = { navController.navigateToContactsExport(it) },
            )
            scannerScreen(
                onBack = { navController.popBackStack() },
                onPickFolder = { navController.navigateToPicker(PickerKind.ChooseFolder, emptyList()) },
                onSaved = { path -> navController.popBackStack(); java.io.File(path).let { f -> openFile(FileItem(f.absolutePath, f.name, false, f.length(), f.lastModified())) } },
            )
            contactsExportScreen(onBack = { navController.popBackStack() }, onCreated = { navController.popBackStack() })
            documentScreen(onBack = { navController.popBackStack() })
            archiveScreen(
                onBack = { navController.popBackStack() },
                onOpenFile = ::openFile,
                onPickFolder = { navController.navigateToPicker(PickerKind.ChooseFolder, emptyList()) },
                onFreeUpSpace = { freeUpSpace() },
                onShowFormats = { navController.navigateToArchiveFormats() },
            )
            safeScreen(onBack = { navController.popBackStack() }, onOpenFile = ::openFile)
            nearbyScreen(onOpenTransfer = { navController.navigateToNearbyTransfer() }, onBack = { navController.popBackStack() })
            nearbyTransferScreen(
                onBack = { navController.popBackStack() },
                onOpenFolder = { path -> navController.popBackStack(); navController.navigateToFolder(path) },
            )
        }
        if (navBusy) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                },
            )
        }

        }
        if (destination?.hasRoute(VideoRoute::class) != true) {
            com.cyberav3s.feature.video.impl.InAppPipHost(onExpand = { path -> navController.navigateToVideo(path) })
        }
        if (showMini) {
            MiniPlayerHost(
                onOpen = { navController.navigateToNowPlaying() },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = if (selectedTab >= 0) 76.dp else 16.dp),
            )
        }

        openWith?.let { item ->
            OpenWithSheet(item, onDismiss = { openWith = null }) { choice, always ->
                if (always) OpenWithMemory.set(context, item, choice)
                openWith = null
                runOpenWith(item, choice)
            }
        }
        if (noTorrentApp) {
            FilesDialog(
                onDismissRequest = { noTorrentApp = false },
                title = stringResource(R.string.torrent_no_app_title),
                body = stringResource(R.string.torrent_no_app_body),
                actions = {
                    DialogButton(stringResource(R.string.op_close), { noTorrentApp = false })
                    DialogButton(stringResource(R.string.torrent_find_app), { noTorrentApp = false; context.openTorrentStoreSearch() }, style = DialogButtonStyle.Primary)
                },
            )
        }
        missingFile?.let { m ->
            FilesDialog(
                onDismissRequest = { missingFile = null },
                title = stringResource(R.string.missing_title),
                body = stringResource(R.string.missing_body, m.name),
                actions = {
                    DialogButton(stringResource(R.string.missing_keep), { missingFile = null })
                    DialogButton(stringResource(R.string.missing_remove), { openFileVm.forgetMissing(m.path); missingFile = null }, style = DialogButtonStyle.Primary)
                },
            )
        }
        if (openingExternal) {
            FilesDialog(
                onDismissRequest = {},
                dismissible = false,
                title = stringResource(R.string.external_opening_file),
                content = {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        com.cyberav3s.core.designsystem.component.FilesLoadingIndicator(size = 24.dp)
                    }
                },
                actions = {},
            )
        }

        OperationHost(
            onOpenFolder = navController::navigateToFolder,
            onChooseFolder = { kind, sources ->
                navController.navigateToPicker(if (kind == com.cyberav3s.core.model.OperationKind.Move) PickerKind.Move else PickerKind.Copy, sources)
            },
            onFreeUpSpace = { freeUpSpace() },
            modifier = Modifier.align(Alignment.BottomCenter).then(snackPadding),
        )

        com.cyberav3s.core.designsystem.component.FilesMessageHost(Modifier.align(Alignment.BottomCenter).then(snackPadding).imePadding())

        AnimatedVisibility(
            visible = selectedTab >= 0,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            val items = TopLevel.entries.map { NavPillItem(it.icon, stringResource(it.label)) }
            FilesBottomBar(
                items = items,
                selectedIndex = selectedTab.coerceAtLeast(0),
                onSelect = { index -> switchTab(TopLevel.entries[index]) },
                hazeState = hazeState,
            )
        }
    }
    }
}

@Composable
private fun DrawerActionRow(
    icon: Int,
    tint: androidx.compose.ui.graphics.Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = FilesTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.cyberav3s.core.designsystem.component.FileTile(icon, size = 40.dp, iconSize = 20.dp, tint = tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, maxLines = 2)
        }
    }
}
