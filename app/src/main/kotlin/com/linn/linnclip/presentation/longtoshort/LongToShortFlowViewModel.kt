package com.linn.linnclip.presentation.longtoshort

import com.linn.linnclip.data.media.VideoMetadataReader
import com.linn.linnclip.domain.repository.LinnClipExporter
import com.linn.linnclip.domain.repository.LinnClipRepository
import com.linn.linnclip.presentation.multivideo.MultiVideoFlowViewModel
import com.linn.linnclip.presentation.multivideo.MultiVideoTool

/** Long to Short flow: best short clips, original audio + Myanmar subtitles. */
class LongToShortFlowViewModel(
    repository: LinnClipRepository,
    metadataReader: VideoMetadataReader,
    exporter: LinnClipExporter,
) : MultiVideoFlowViewModel(
    tool = MultiVideoTool.LONG_TO_SHORT,
    repository = repository,
    metadataReader = metadataReader,
    exporter = exporter,
) {
    fun startLongToShort() = start()

    fun cancelLongToShort() = cancel()
}
