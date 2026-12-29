package com.apple.preview.android

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.lifecycleScope
import com.apple.preview.android.home.LibraryScreen
import com.apple.preview.android.home.LibraryViewModel
import com.apple.preview.android.settings.AppStrings
import com.apple.preview.android.settings.LocalAppStrings
import com.apple.preview.android.viewer.PreviewReaderScreen
import com.apple.preview.android.viewer.ReaderViewModel
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.liquidglass.PreviewMotion
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val libraryViewModel: LibraryViewModel by viewModels()
    private val readerViewModel: ReaderViewModel by viewModels()
    private var incomingPdfUri = mutableStateOf<Uri?>(null)
    private var skipNextResumeRefresh = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Eagerly instantiate LibraryViewModel before setContent so DB/folder state starts immediately
        val libVm = libraryViewModel
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        handleIncomingIntent(intent)

        // Keep the launch splash on screen for the brief moment until the initial library snapshot is ready,
        // preventing any first-frame flash of an empty list (with a 650ms safety cap).
        val contentView = findViewById<View>(android.R.id.content)
        val launchStartMs = SystemClock.uptimeMillis()
        contentView.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    val ready = libVm.uiState.value.isInitialReady ||
                        (SystemClock.uptimeMillis() - launchStartMs) >= 650L
                    if (ready) {
                        contentView.viewTreeObserver.removeOnPreDrawListener(this)
                    }
                    return ready
                }
            }
        )

        setContent {
            val systemDark = isSystemInDarkTheme()
            var activeBookId by rememberSaveable { mutableStateOf<String?>(null) }

            val libState by libraryViewModel.uiState.collectAsState()
            val readerState by readerViewModel.uiState.collectAsState()
            val settingsStore = (application as PreviewApp).settingsStore
            val appSettings by settingsStore.settings.collectAsState()
            val darkTheme = appSettings.darkThemeOverride ?: systemDark

            // Dynamically keep Android status & navigation bar icons crisp in both Light & Dark themes
            LaunchedEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    libraryViewModel.importPdfUri(uri) { imported ->
                        activeBookId = imported.id
                        readerViewModel.openBook(imported.id)
                    }
                }
            }

            // Open PDF when launched via external VIEW or SEND (Share) intent
            val pendingUri = incomingPdfUri.value
            LaunchedEffect(pendingUri) {
                if (pendingUri != null) {
                    incomingPdfUri.value = null
                    val filePath = if (pendingUri.scheme == "file") pendingUri.path else null
                    val localFile = filePath?.let { java.io.File(it) }
                    if (localFile != null && localFile.exists() && localFile.isFile) {
                        libraryViewModel.openDevicePdfFile(localFile) { imported ->
                            activeBookId = imported.id
                            readerViewModel.openBook(imported.id)
                        }
                    } else {
                        libraryViewModel.importPdfUri(pendingUri) { imported ->
                            activeBookId = imported.id
                            readerViewModel.openBook(imported.id)
                        }
                    }
                }
            }

            // Pure Apple Liquid Glass root: disable Android stretch overscroll, provide live CN/EN strings & UI font scale globally!
            val baseDensity = LocalDensity.current
            val scaledDensity = remember(baseDensity, appSettings.uiFontSize) {
                Density(
                    density = baseDensity.density,
                    fontScale = baseDensity.fontScale * appSettings.uiFontSize.scale
                )
            }
            @OptIn(ExperimentalFoundationApi::class)
            CompositionLocalProvider(
                LocalOverscrollConfiguration provides null,
                LocalAppStrings provides AppStrings.forLanguage(appSettings.language),
                LocalDensity provides scaledDensity
            ) {
                AnimatedContent(
                targetState = activeBookId,
                transitionSpec = {
                    if (targetState != null) {
                        (scaleIn(initialScale = 0.94f, animationSpec = PreviewMotion.appleSpring()) +
                            fadeIn(animationSpec = PreviewMotion.appleSpring())) togetherWith
                            (scaleOut(targetScale = 1.04f, animationSpec = PreviewMotion.appleSpring()) +
                                fadeOut(animationSpec = PreviewMotion.appleSpring()))
                    } else {
                        (scaleIn(initialScale = 1.03f, animationSpec = PreviewMotion.appleSpring()) +
                            fadeIn(animationSpec = PreviewMotion.appleSpring())) togetherWith
                            (scaleOut(targetScale = 0.94f, animationSpec = PreviewMotion.appleSpring()) +
                                fadeOut(animationSpec = PreviewMotion.appleSpring()))
                    }
                },
                label = "rootNav"
            ) { openId ->
                if (openId == null) {
                    LibraryScreen(
                        state = libState,
                        settings = appSettings,
                        darkTheme = darkTheme,
                        onSelectThemeOverride = { settingsStore.setDarkThemeOverride(it) },
                        onSelectLanguage = { settingsStore.setLanguage(it) },
                        onSelectUiFontSize = { settingsStore.setUiFontSize(it) },
                        onSelectHighlightMode = { settingsStore.setHighlightMode(it) },
                        onSelectHighlightColor = { settingsStore.setHighlightColor(it) },
                        onSelectToastLevel = { settingsStore.setToastFeedbackLevel(it) },
                        onToggleReadingProgressBar = { settingsStore.setShowReadingProgressBar(it) },
                        onToggleFullSizeFolderCard = { settingsStore.setFullSizeFolderCard(it) },
                        onToggleHomeSidebarDefault = { settingsStore.setHomeSidebarDefaultOpen(it) },
                        onSelectStartupHomeTab = { settingsStore.setStartupHomeTab(it) },
                        onToggleCustomSort = { enabled ->
                            settingsStore.setEnableCustomSort(enabled)
                            if (!enabled && libState.sort == com.apple.preview.android.home.LibrarySort.CUSTOM) {
                                libraryViewModel.setSort(com.apple.preview.android.home.LibrarySort.RECENT)
                            }
                        },
                        onToggleTapFullScreen = { settingsStore.setTapToToggleFullScreen(it) },
                        onSelectSettingsEntryLocation = { settingsStore.setSettingsEntryLocation(it) },
                        onSelectSection = { libraryViewModel.selectSection(it) },
                        onOpenBook = { book ->
                            activeBookId = book.id
                            readerViewModel.openBook(book.id)
                        },
                        onImportPdfClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                        onSearchChange = { libraryViewModel.onSearchChange(it) },
                        onToggleGrid = { libraryViewModel.setGridView(it) },
                        onSelectSort = { libraryViewModel.setSort(it) },
                        onMoveBookCustomOrder = { bookId, delta -> libraryViewModel.moveBookInCustomOrder(bookId, delta) },
                        onCreateVirtualFolder = { name, bookId -> libraryViewModel.createVirtualFolder(name, bookId) },
                        onRenameVirtualFolder = { id, name -> libraryViewModel.renameVirtualFolder(id, name) },
                        onDeleteVirtualFolder = { libraryViewModel.deleteVirtualFolder(it) },
                        onOpenVirtualFolder = { libraryViewModel.openVirtualFolder(it) },
                        onToggleBookInVirtualFolder = { fid, bid -> libraryViewModel.toggleBookInVirtualFolder(fid, bid) },
                        onSetVirtualFolderBooks = { fid, ids -> libraryViewModel.setVirtualFolderBooks(fid, ids) },
                        onRemoveBookFromVirtualFolder = { fid, bid -> libraryViewModel.removeBookFromVirtualFolder(fid, bid) },
                        onNavigateDeviceDir = { libraryViewModel.navigateToDeviceDir(it) },
                        onNavigateDeviceUp = { libraryViewModel.navigateDeviceUp() },
                        onOpenDevicePdfFile = { file ->
                            libraryViewModel.openDevicePdfFile(file) { imported ->
                                activeBookId = imported.id
                                readerViewModel.openBook(imported.id)
                            }
                        },
                        onDeleteBook = { libraryViewModel.deleteBook(it) }
                    )
                } else {
                    PreviewReaderScreen(
                        viewModel = readerViewModel,
                        state = readerState,
                        settings = appSettings,
                        darkTheme = darkTheme,
                        onToggleTheme = { settingsStore.setDarkTheme(!darkTheme) },
                        onSelectLanguage = { settingsStore.setLanguage(it) },
                        onSelectUiFontSize = { settingsStore.setUiFontSize(it) },
                        onSelectHighlightMode = { settingsStore.setHighlightMode(it) },
                        onSelectHighlightColor = { settingsStore.setHighlightColor(it) },
                        onSelectToastLevel = { settingsStore.setToastFeedbackLevel(it) },
                        onExitToLibrary = { activeBookId = null }
                    )
                }
            }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (skipNextResumeRefresh) {
            skipNextResumeRefresh = false
            return
        }
        libraryViewModel.refreshStoragePermissionAndDir()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onPause() {
        super.onPause()
        lifecycleScope.launch {
            readerViewModel.persistReadingStateNow()
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (uri != null) incomingPdfUri.value = uri
            }
            Intent.ACTION_SEND -> {
                val uri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (uri != null) incomingPdfUri.value = uri
            }
        }
    }
}
