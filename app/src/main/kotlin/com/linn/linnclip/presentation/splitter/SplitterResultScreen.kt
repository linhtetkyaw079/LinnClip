package com.linn.linnclip.presentation.splitter

import androidx.compose.runtime.Composable
import com.linn.linnclip.presentation.multivideo.MultiVideoResultScreen
import com.linn.linnclip.presentation.multivideo.MultiVideoTool

/** Splitter result: every part, tap to play, download and share each. */
@Composable
fun SplitterResultScreen(
    viewModel: SplitterFlowViewModel,
    onCreateAnother: () -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    MultiVideoResultScreen(
        tool = MultiVideoTool.SPLITTER,
        viewModel = viewModel,
        onCreateAnother = onCreateAnother,
        onDone = onDone,
        onBack = onBack,
    )
}
