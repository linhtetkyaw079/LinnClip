package com.linn.linnclip.presentation.longtoshort

import androidx.compose.runtime.Composable
import com.linn.linnclip.presentation.multivideo.MultiVideoProcessingScreen
import com.linn.linnclip.presentation.multivideo.MultiVideoTool

/** Long to Short processing: progress/stage; back auto-cancels + refund. */
@Composable
fun LongToShortProcessingScreen(
    viewModel: LongToShortFlowViewModel,
    onDone: () -> Unit,
    onBack: () -> Unit,
    onOpenPlans: () -> Unit,
) {
    MultiVideoProcessingScreen(
        tool = MultiVideoTool.LONG_TO_SHORT,
        viewModel = viewModel,
        onDone = onDone,
        onBack = onBack,
        onOpenPlans = onOpenPlans,
    )
}
