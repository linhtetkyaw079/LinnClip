package com.linn.linnclip.presentation.splitter

import androidx.compose.runtime.Composable
import com.linn.linnclip.presentation.multivideo.MultiVideoProcessingScreen
import com.linn.linnclip.presentation.multivideo.MultiVideoTool

/** Splitter processing: progress/stage; back auto-cancels + refund. */
@Composable
fun SplitterProcessingScreen(
    viewModel: SplitterFlowViewModel,
    onDone: () -> Unit,
    onBack: () -> Unit,
    onOpenPlans: () -> Unit,
) {
    MultiVideoProcessingScreen(
        tool = MultiVideoTool.SPLITTER,
        viewModel = viewModel,
        onDone = onDone,
        onBack = onBack,
        onOpenPlans = onOpenPlans,
    )
}
