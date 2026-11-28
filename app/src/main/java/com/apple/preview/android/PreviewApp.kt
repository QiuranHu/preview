package com.apple.preview.android

import android.app.Application
import com.apple.preview.android.settings.PreviewSettingsStore
import com.apple.preview.storage.BookLibraryRepository

class PreviewApp : Application() {
    lateinit var libraryRepository: BookLibraryRepository
        private set
    lateinit var settingsStore: PreviewSettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        libraryRepository = BookLibraryRepository(this)
        settingsStore = PreviewSettingsStore(this)
    }
}
