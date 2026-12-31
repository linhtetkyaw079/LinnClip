package com.linn.linnclip.presentation.splitter

import androidx.compose.runtime.Composable
import com.linn.linnclip.presentation.multivideo.MultiVideoCreateScreen
import com.linn.linnclip.presentation.multivideo.MultiVideoTool

/** Create step for Splitter: source + part-length chips (1/2/3/5 min). */
@Composable
fun CreateSplitterScreen(
    viewModel: SplitterFlowViewModel,
    onStart: () -> Unit,
    onBack: () -> Unit,
) {
    MultiVideoCreateScreen(
        tool = MultiVideoTool.SPLITTER,
        viewModel = viewModel,
        onStart = onStart,
        onBack = onBack,
    )
}
