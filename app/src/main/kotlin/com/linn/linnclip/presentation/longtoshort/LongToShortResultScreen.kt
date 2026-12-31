package com.linn.linnclip.presentation.longtoshort

import androidx.compose.runtime.Composable
import com.linn.linnclip.presentation.multivideo.MultiVideoResultScreen
import com.linn.linnclip.presentation.multivideo.MultiVideoTool

/** Long to Short result: every clip, tap to play, download and share each. */
@Composable
fun LongToShortResultScreen(
    viewModel: LongToShortFlowViewModel,
    onCreateAnother: () -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    MultiVideoResultScreen(
        tool = MultiVideoTool.LONG_TO_SHORT,
        viewModel = viewModel,
        onCreateAnother = onCreateAnother,
        onDone = onDone,
        onBack = onBack,
    )
}
