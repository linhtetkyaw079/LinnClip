package com.linn.linnclip.presentation.navigation

import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.linn.linnclip.di.AppContainer
import com.linn.linnclip.presentation.home.HomeViewModel
import com.linn.linnclip.presentation.dhamma.DhammaFlowViewModel
import com.linn.linnclip.presentation.longtoshort.LongToShortFlowViewModel
import com.linn.linnclip.presentation.splitter.SplitterFlowViewModel
import com.linn.linnclip.presentation.library.LibraryViewModel
import com.linn.linnclip.presentation.login.LoginViewModel
import com.linn.linnclip.presentation.plans.PlansViewModel
import com.linn.linnclip.presentation.clip.LinnClipFlowViewModel
import com.linn.linnclip.presentation.settings.SettingsViewModel
import com.linn.linnclip.presentation.subtitles.SubtitlesFlowViewModel
import com.linn.linnclip.presentation.translate.TranslateFlowViewModel
import com.linn.linnclip.presentation.voiceover.VoiceoverFlowViewModel

/** Factories that build ViewModels from the manual DI container. */
object AppViewModelFactories {

    fun settings(container: AppContainer) = viewModelFactory {
        initializer {
            SettingsViewModel(
                authStore = container.authStore,
                repository = container.linnClipRepository,
                onSessionExpired = {
                    container.loginNotice.value =
                        "Session expired. Please log in again."
                },
            )
        }
    }

    fun login(container: AppContainer) = viewModelFactory {
        initializer { LoginViewModel(container.authStore) }
    }

    fun recapFlow(container: AppContainer) = viewModelFactory {
        initializer {
            LinnClipFlowViewModel(
                repository = container.linnClipRepository,
                metadataReader = container.videoMetadataReader,
                exporter = container.linnClipExporter,
            )
        }
    }

    fun subtitlesFlow(container: AppContainer) = viewModelFactory {
        initializer {
            SubtitlesFlowViewModel(
                repository = container.linnClipRepository,
                metadataReader = container.videoMetadataReader,
                exporter = container.linnClipExporter,
            )
        }
    }

    fun translateFlow(container: AppContainer) = viewModelFactory {
        initializer {
            TranslateFlowViewModel(
                repository = container.linnClipRepository,
                metadataReader = container.videoMetadataReader,
                exporter = container.linnClipExporter,
            )
        }
    }

    fun voiceoverFlow(container: AppContainer) = viewModelFactory {
        initializer {
            VoiceoverFlowViewModel(
                repository = container.linnClipRepository,
                metadataReader = container.videoMetadataReader,
                exporter = container.linnClipExporter,
            )
        }
    }

    fun splitterFlow(container: AppContainer) = viewModelFactory {
        initializer {
            SplitterFlowViewModel(
                repository = container.linnClipRepository,
                metadataReader = container.videoMetadataReader,
                exporter = container.linnClipExporter,
            )
        }
    }

    fun longToShortFlow(container: AppContainer) = viewModelFactory {
        initializer {
            LongToShortFlowViewModel(
                repository = container.linnClipRepository,
                metadataReader = container.videoMetadataReader,
                exporter = container.linnClipExporter,
            )
        }
    }

    fun dhammaFlow(container: AppContainer) = viewModelFactory {
        initializer {
            DhammaFlowViewModel(
                repository = container.linnClipRepository,
                metadataReader = container.videoMetadataReader,
                exporter = container.linnClipExporter,
            )
        }
    }

    fun library(container: AppContainer) = viewModelFactory {
        initializer { LibraryViewModel(container.linnClipRepository) }
    }

    fun home(container: AppContainer) = viewModelFactory {
        initializer { HomeViewModel(container.linnClipRepository) }
    }

    fun plans(container: AppContainer) = viewModelFactory {
        initializer { PlansViewModel(container.linnClipRepository) }
    }
}
