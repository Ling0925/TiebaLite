package com.huanchengfly.tieba.post.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import com.huanchengfly.tieba.post.LocalDevicePosture
import com.huanchengfly.tieba.post.arch.BaseComposeActivity.Companion.LocalWindowSizeClass
import com.huanchengfly.tieba.post.ui.common.windowsizeclass.WindowSizeClass
import com.huanchengfly.tieba.post.ui.common.windowsizeclass.WindowWidthSizeClass
import com.huanchengfly.tieba.post.ui.utils.DevicePosture

@Immutable
data class FoldBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

enum class AdaptiveFoldOrientation {
    Vertical,
    Horizontal,
}

/**
 * 折叠屏双面板中内容的固定位置。
 *
 * Start 对应左侧或上方，End 对应右侧或下方。页面需要自行声明语义位置，
 * 这样详情内容不会因为两块物理屏幕尺寸略有差异而在姿态切换后跳到另一边。
 */
enum class AdaptivePanePlacement {
    Start,
    End,
}

enum class AdaptivePaneMode {
    Single,
    Wide,
    Book,
    Tabletop,
}

@Immutable
data class AdaptiveLayoutInfo(
    val windowSizeClass: WindowSizeClass,
    val foldBounds: FoldBounds? = null,
    val foldOrientation: AdaptiveFoldOrientation? = null,
    val isSeparating: Boolean = false,
) {
    val paneMode: AdaptivePaneMode
        get() = when {
            isSeparating && foldOrientation == AdaptiveFoldOrientation.Vertical -> AdaptivePaneMode.Book
            isSeparating && foldOrientation == AdaptiveFoldOrientation.Horizontal -> AdaptivePaneMode.Tabletop
            windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact -> AdaptivePaneMode.Wide
            else -> AdaptivePaneMode.Single
        }

    /**
     * 判断论坛是否应同时显示列表和详情。
     *
     * 只有书本形态具备天然的左右语义；普通大屏则在足够宽时启用。中等宽窗口和
     * 横向折叠维持单页，避免把论坛列表和帖子详情硬压进不适合阅读的区域。
     */
    val supportsListDetail: Boolean
        get() = paneMode == AdaptivePaneMode.Book ||
            windowSizeClass.widthSizeClass == WindowWidthSizeClass.Expanded

    /**
     * 判断当前窗口是否有空间承载辅助面板。
     *
     * 与列表详情采用同一阈值，让回复、操作或子回复只在可稳定分栏的窗口中出现，
     * 避免在中等宽或横向折叠状态下挤压正文。
     */
    val supportsSupportingPane: Boolean
        get() = paneMode == AdaptivePaneMode.Book ||
            windowSizeClass.widthSizeClass == WindowWidthSizeClass.Expanded

    /**
     * Keeps text-heavy screens readable on unfolded displays while remaining a no-op on phones.
     */
    val readingContentMaxWidth: Dp
        get() = when (windowSizeClass.widthSizeClass) {
            WindowWidthSizeClass.Compact -> 600.dp
            WindowWidthSizeClass.Medium -> 760.dp
            WindowWidthSizeClass.Expanded -> 840.dp
            else -> 840.dp
        }

}

@Composable
fun currentAdaptiveLayoutInfo(): AdaptiveLayoutInfo {
    val windowSizeClass = LocalWindowSizeClass.current
    val devicePosture = LocalDevicePosture.current.value

    return remember(windowSizeClass, devicePosture) {
        when (devicePosture) {
            is DevicePosture.BookPosture -> AdaptiveLayoutInfo(
                windowSizeClass = windowSizeClass,
                foldBounds = devicePosture.hingePosition.toFoldBounds(),
                foldOrientation = AdaptiveFoldOrientation.Vertical,
                isSeparating = true,
            )

            is DevicePosture.Separating -> AdaptiveLayoutInfo(
                windowSizeClass = windowSizeClass,
                foldBounds = devicePosture.hingePosition.toFoldBounds(),
                foldOrientation = if (devicePosture.orientation == FoldingFeature.Orientation.VERTICAL) {
                    AdaptiveFoldOrientation.Vertical
                } else {
                    AdaptiveFoldOrientation.Horizontal
                },
                isSeparating = true,
            )

            DevicePosture.NormalPosture -> AdaptiveLayoutInfo(
                windowSizeClass = windowSizeClass,
            )
        }
    }
}

/**
 * 将单一阅读页面置于指定的物理面板，并在普通大屏上限制正文宽度。
 *
 * [panePlacement] 由页面声明内容的语义位置，而不是按两边尺寸临时选择；这样从论坛进入
 * 的详情和直接打开的帖子都能稳定地出现在同一侧，并始终避开铰链。
 */
@Composable
fun AdaptiveContentPane(
    maxContentWidth: Dp,
    panePlacement: AdaptivePanePlacement,
    modifier: Modifier = Modifier,
    layoutInfo: AdaptiveLayoutInfo = currentAdaptiveLayoutInfo(),
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val foldBounds = layoutInfo.foldBounds

        if (!layoutInfo.isSeparating || foldBounds == null) {
            FullAdaptivePane(maxContentWidth = maxContentWidth, content = content)
            return@BoxWithConstraints
        }

        when (layoutInfo.foldOrientation) {
            AdaptiveFoldOrientation.Vertical -> {
                val foldStart = with(density) { foldBounds.left.toDp() }.coerceIn(0.dp, maxWidth)
                val foldEnd = with(density) { foldBounds.right.toDp() }.coerceIn(0.dp, maxWidth)
                val startPaneWidth = foldStart
                val endPaneWidth = (maxWidth - foldEnd).coerceAtLeast(0.dp)

                if (startPaneWidth <= 0.dp && endPaneWidth <= 0.dp) {
                    FullAdaptivePane(maxContentWidth = maxContentWidth, content = content)
                } else {
                    val useStartPane = when {
                        startPaneWidth <= 0.dp -> false
                        endPaneWidth <= 0.dp -> true
                        else -> panePlacement == AdaptivePanePlacement.Start
                    }
                    Box(
                        modifier = Modifier
                            .width(if (useStartPane) startPaneWidth else endPaneWidth)
                            .fillMaxHeight()
                            .align(if (useStartPane) Alignment.TopStart else Alignment.TopEnd),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = maxContentWidth)
                                .fillMaxSize(),
                        ) {
                            content()
                        }
                    }
                }
            }

            AdaptiveFoldOrientation.Horizontal -> {
                val foldStart = with(density) { foldBounds.top.toDp() }.coerceIn(0.dp, maxHeight)
                val foldEnd = with(density) { foldBounds.bottom.toDp() }.coerceIn(0.dp, maxHeight)
                val topPaneHeight = foldStart
                val bottomPaneHeight = (maxHeight - foldEnd).coerceAtLeast(0.dp)

                if (topPaneHeight <= 0.dp && bottomPaneHeight <= 0.dp) {
                    FullAdaptivePane(maxContentWidth = maxContentWidth, content = content)
                } else {
                    val useTopPane = when {
                        topPaneHeight <= 0.dp -> false
                        bottomPaneHeight <= 0.dp -> true
                        else -> panePlacement == AdaptivePanePlacement.Start
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (useTopPane) topPaneHeight else bottomPaneHeight)
                            .align(if (useTopPane) Alignment.TopCenter else Alignment.BottomCenter),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = maxContentWidth)
                                .fillMaxSize(),
                        ) {
                            content()
                        }
                    }
                }
            }

            null -> FullAdaptivePane(maxContentWidth = maxContentWidth, content = content)
        }
    }
}

/**
 * 根据窗口和折叠姿态排列主内容与辅助内容。
 *
 * 垂直分隔折叠时分别使用左右两个物理面板，水平分隔折叠时使用上下两个面板；
 * [mainPanePlacement] 让调用方定义主内容所在的一侧。没有真实折痕的大屏仍使用稳定比例，
 * 从而避开铰链并保持两个内容区域各自的状态。
 */
@Composable
fun AdaptivePaneScaffold(
    supportingPaneVisible: Boolean,
    modifier: Modifier = Modifier,
    layoutInfo: AdaptiveLayoutInfo = currentAdaptiveLayoutInfo(),
    verticalMainPaneWeight: Float = 0.42f,
    horizontalMainPaneWeight: Float = 0.58f,
    mainPanePlacement: AdaptivePanePlacement = AdaptivePanePlacement.Start,
    mainContent: @Composable BoxScope.() -> Unit,
    supportingContent: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    // 限制比例以保证主区和辅助区都保有可操作空间，调用方的异常参数不会压扁任一面板。
    val verticalPaneWeight = verticalMainPaneWeight.coerceIn(0.2f, 0.8f)
    val horizontalPaneWeight = horizontalMainPaneWeight.coerceIn(0.2f, 0.8f)
    val mainUsesStartPane = mainPanePlacement == AdaptivePanePlacement.Start

    BoxWithConstraints(modifier = modifier) {
        if (!supportingPaneVisible || !layoutInfo.supportsSupportingPane) {
            Box(modifier = Modifier.fillMaxSize()) {
                mainContent()
            }
            return@BoxWithConstraints
        }

        val foldBounds = layoutInfo.foldBounds
        if (layoutInfo.isSeparating && foldBounds != null) {
            when (layoutInfo.foldOrientation) {
                AdaptiveFoldOrientation.Vertical -> {
                    val startPaneWidth = with(density) { foldBounds.left.toDp() }
                        .coerceIn(0.dp, maxWidth)
                    val endPaneWidth = (maxWidth - with(density) { foldBounds.right.toDp() })
                        .coerceAtLeast(0.dp)

                    if (startPaneWidth > 0.dp && endPaneWidth > 0.dp) {
                        Box(
                            modifier = Modifier
                                .width(startPaneWidth)
                                .fillMaxHeight()
                                .align(Alignment.TopStart),
                        ) {
                            if (mainUsesStartPane) mainContent() else supportingContent()
                        }
                        Box(
                            modifier = Modifier
                                .width(endPaneWidth)
                                .fillMaxHeight()
                                .align(Alignment.TopEnd),
                        ) {
                            if (mainUsesStartPane) supportingContent() else mainContent()
                        }
                        return@BoxWithConstraints
                    }
                }

                AdaptiveFoldOrientation.Horizontal -> {
                    val topPaneHeight = with(density) { foldBounds.top.toDp() }
                        .coerceIn(0.dp, maxHeight)
                    val bottomPaneHeight = (maxHeight - with(density) { foldBounds.bottom.toDp() })
                        .coerceAtLeast(0.dp)

                    if (topPaneHeight > 0.dp && bottomPaneHeight > 0.dp) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(topPaneHeight)
                                .align(Alignment.TopCenter),
                        ) {
                            if (mainUsesStartPane) mainContent() else supportingContent()
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(bottomPaneHeight)
                                .align(Alignment.BottomCenter),
                        ) {
                            if (mainUsesStartPane) supportingContent() else mainContent()
                        }
                        return@BoxWithConstraints
                    }
                }

                null -> Unit
            }
        }

        if (layoutInfo.foldOrientation == AdaptiveFoldOrientation.Horizontal) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (mainUsesStartPane) {
                    Box(modifier = Modifier.weight(horizontalPaneWeight).fillMaxWidth()) {
                        mainContent()
                    }
                    Box(modifier = Modifier.weight(1f - horizontalPaneWeight).fillMaxWidth()) {
                        supportingContent()
                    }
                } else {
                    Box(modifier = Modifier.weight(1f - horizontalPaneWeight).fillMaxWidth()) {
                        supportingContent()
                    }
                    Box(modifier = Modifier.weight(horizontalPaneWeight).fillMaxWidth()) {
                        mainContent()
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                if (mainUsesStartPane) {
                    Box(modifier = Modifier.weight(verticalPaneWeight).fillMaxHeight()) {
                        mainContent()
                    }
                    Box(modifier = Modifier.weight(1f - verticalPaneWeight).fillMaxHeight()) {
                        supportingContent()
                    }
                } else {
                    Box(modifier = Modifier.weight(1f - verticalPaneWeight).fillMaxHeight()) {
                        supportingContent()
                    }
                    Box(modifier = Modifier.weight(verticalPaneWeight).fillMaxHeight()) {
                        mainContent()
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.FullAdaptivePane(
    maxContentWidth: Dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = maxContentWidth)
                .fillMaxSize(),
        ) {
            content()
        }
    }
}

private fun android.graphics.Rect.toFoldBounds(): FoldBounds = FoldBounds(
    left = left,
    top = top,
    right = right,
    bottom = bottom,
)
