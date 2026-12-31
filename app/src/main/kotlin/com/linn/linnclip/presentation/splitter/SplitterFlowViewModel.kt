package com.linn.linnclip.presentation.splitter

import com.linn.linnclip.data.media.VideoMetadataReader
import com.linn.linnclip.domain.repository.LinnClipExporter
import com.linn.linnclip.domain.repository.LinnClipRepository
import com.linn.linnclip.presentation.multivideo.MultiVideoFlowViewModel
import com.linn.linnclip.presentation.multivideo.MultiVideoTool

/** Splitter flow: cut a long video into equal parts. */
class SplitterFlowViewModel(
    repository: LinnClipRepository,
    metadataReader: VideoMetadataReader,
    exporter: LinnClipExporter,
) : MultiVideoFlowViewModel(
    tool = MultiVideoTool.SPLITTER,
    repository = repository,
    metadataReader = metadataReader,
    exporter = exporter,
) {
    fun startSplitter() = start()

    fun cancelSplitter() = cancel()
}
