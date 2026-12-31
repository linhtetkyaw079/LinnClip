package com.linn.linnclip.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.linn.linnclip.data.local.DataStoreAuthStore
import com.linn.linnclip.data.local.LinnClipLibraryStore
import com.linn.linnclip.data.media.MediaStoreExporter
import com.linn.linnclip.data.media.VideoMetadataReader
import com.linn.linnclip.data.repository.LinnClipRepositoryImpl
import com.linn.linnclip.domain.repository.AuthStore
import com.linn.linnclip.domain.repository.LinnClipExporter
import com.linn.linnclip.domain.repository.LinnClipRepository
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    private val preferencesDataStore: DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { appContext.preferencesDataStoreFile(SETTINGS_NAME) },
        )

    val authStore: AuthStore = DataStoreAuthStore(preferencesDataStore)

    /**
     * One-shot notice for the Login screen (e.g. "Session expired..."),
     * set when an API call is rejected with 401. Cleared on login/logout.
     */
    val loginNotice = MutableStateFlow<String?>(null)

    val videoMetadataReader = VideoMetadataReader(appContext)

    val linnClipExporter: LinnClipExporter = MediaStoreExporter(appContext.contentResolver)

    private val libraryStore = LinnClipLibraryStore(File(appContext.filesDir, LIBRARY_FILE_NAME))

    val linnClipRepository: LinnClipRepository = LinnClipRepositoryImpl(
        appContext = appContext,
        cacheDir = File(appContext.cacheDir, PROXY_CACHE_DIR_NAME),
        authStore = authStore,
        libraryStore = libraryStore,
        contentResolver = appContext.contentResolver,
        videoDir = File(appContext.filesDir, CLIP_VIDEO_DIR_NAME),
        subtitleDir = File(appContext.filesDir, SUBTITLE_DIR_NAME),
        voiceoverDir = File(appContext.filesDir, VOICEOVER_DIR_NAME),
        translateDir = File(appContext.filesDir, TRANSLATE_DIR_NAME),
        splitterDir = File(appContext.filesDir, SPLITTER_DIR_NAME),
        longToShortDir = File(appContext.filesDir, LONG_TO_SHORT_DIR_NAME),
        dhammaDir = File(appContext.filesDir, DHAMMA_DIR_NAME),
        onSessionExpired = {
            loginNotice.value = "Session expired. Please log in again."
        },
    )

    private companion object {
        const val SETTINGS_NAME = "linn_recap_settings"
        const val LIBRARY_FILE_NAME = "recap_library.json"
        const val CLIP_VIDEO_DIR_NAME = "recap_videos"
        const val SUBTITLE_DIR_NAME = "subtitles"
        const val VOICEOVER_DIR_NAME = "voiceover"
        const val TRANSLATE_DIR_NAME = "translate"
        const val SPLITTER_DIR_NAME = "splitter"
        const val LONG_TO_SHORT_DIR_NAME = "longtoshort"
        const val DHAMMA_DIR_NAME = "dhamma"
        const val PROXY_CACHE_DIR_NAME = "proxy_local"
    }
}
