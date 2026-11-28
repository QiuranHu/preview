package com.apple.preview.android

import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.apple.preview.android.home.LibraryScreen
import com.apple.preview.android.home.LibraryViewModel
import com.apple.preview.android.viewer.PreviewReaderScreen
import com.apple.preview.android.viewer.ReaderViewModel
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.liquidglass.PreviewMotion
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val libraryViewModel: LibraryViewModel by viewModels()
    private val readerViewModel: ReaderViewModel by viewModels()
    private var incomingPdfUri = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        handleIncomingIntent(intent)

        setContent {
            val systemDark = isSystemInDarkTheme()
            var darkTheme by rememberSaveable { mutableStateOf(systemDark) }
            var activeBookId by rememberSaveable { mutableStateOf<String?>(null) }

            // Dynamically keep Android status & navigation bar icons crisp in both Light & Dark themes
            LaunchedEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            val libState by libraryViewModel.uiState.collectAsState()
            val readerState by readerViewModel.uiState.collectAsState()
            val settingsStore = (application as PreviewApp).settingsStore
            val appSettings by settingsStore.settings.collectAsState()

            val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    libraryViewModel.importPdfUri(uri) { imported ->
                        activeBookId = imported.id
                        readerViewModel.openBook(imported.id)
                    }
                }
            }

            val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
                if (treeUri != null) {
                    libraryViewModel.addWatchedFolder(treeUri)
                }
            }

            // Open PDF when launched via external VIEW intent
            val pendingUri = incomingPdfUri.value
            LaunchedEffect(pendingUri) {
                if (pendingUri != null) {
                    incomingPdfUri.value = null
                    libraryViewModel.importPdfUri(pendingUri) { imported ->
                        activeBookId = imported.id
                        readerViewModel.openBook(imported.id)
                    }
                }
            }

            // Pure Apple Liquid Glass root: disable Android stretch overscroll globally for crisp Apple physics!
            @OptIn(ExperimentalFoundationApi::class)
            CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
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
                        onToggleTheme = { darkTheme = !darkTheme },
                        onSelectHighlightMode = { settingsStore.setHighlightMode(it) },
                        onSelectHighlightColor = { settingsStore.setHighlightColor(it) },
                        onSelectSection = { libraryViewModel.selectSection(it) },
                        onOpenBook = { book ->
                            activeBookId = book.id
                            readerViewModel.openBook(book.id)
                        },
                        onImportPdfClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                        onLinkFolderClick = { folderPicker.launch(null) },
                        onSearchChange = { libraryViewModel.onSearchChange(it) },
                        onToggleGrid = { libraryViewModel.setGridView(it) },
                        onSelectSort = { libraryViewModel.setSort(it) },
                        onDeleteBook = { libraryViewModel.deleteBook(it) }
                    )
                } else {
                    PreviewReaderScreen(
                        viewModel = readerViewModel,
                        state = readerState,
                        settings = appSettings,
                        darkTheme = darkTheme,
                        onToggleTheme = { darkTheme = !darkTheme },
                        onSelectHighlightMode = { settingsStore.setHighlightMode(it) },
                        onSelectHighlightColor = { settingsStore.setHighlightColor(it) },
                        onExitToLibrary = { activeBookId = null }
                    )
                }
            }
            }
        }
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
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { incomingPdfUri.value = it }
        }
    }
}
