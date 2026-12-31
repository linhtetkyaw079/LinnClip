package com.linn.linnclip.presentation.longtoshort

import androidx.compose.runtime.Composable
import com.linn.linnclip.presentation.multivideo.MultiVideoCreateScreen
import com.linn.linnclip.presentation.multivideo.MultiVideoTool

/** Create step for Long to Short: source + clip count 1-5, original_mm. */
@Composable
fun CreateLongToShortScreen(
    viewModel: LongToShortFlowViewModel,
    onStart: () -> Unit,
    onBack: () -> Unit,
) {
    MultiVideoCreateScreen(
        tool = MultiVideoTool.LONG_TO_SHORT,
        viewModel = viewModel,
        onStart = onStart,
        onBack = onBack,
    )
}
