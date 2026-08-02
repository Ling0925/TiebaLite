package com.huanchengfly.tieba.post.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
     * Keeps text-heavy screens readable on unfolded displays while remaining a no-op on phones.
     */
    val readingContentMaxWidth: Dp
        get() = when (windowSizeClass.widthSizeClass) {
            WindowWidthSizeClass.Compact -> 600.dp
            WindowWidthSizeClass.Medium -> 760.dp
            WindowWidthSizeClass.Expanded -> 840.dp
            else -> 840.dp
        }

    /**
     * Forum feeds can be slightly wider than article-style reading content.
     */
    val feedContentMaxWidth: Dp
        get() = when (windowSizeClass.widthSizeClass) {
            WindowWidthSizeClass.Compact -> 600.dp
            WindowWidthSizeClass.Medium -> 800.dp
            WindowWidthSizeClass.Expanded -> 960.dp
            else -> 960.dp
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
 * Centers content on wide windows and keeps it entirely inside one logical pane when a separating
 * fold or hinge is present. Compact windows retain the same full-width behavior as before.
 */
@Composable
fun AdaptiveContentPane(
    maxContentWidth: Dp,
    modifier: Modifier = Modifier,
    layoutInfo: AdaptiveLayoutInfo = currentAdaptiveLayoutInfo(),
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val foldBounds = layoutInfo.foldBounds
        val shouldSeparate = layoutInfo.isSeparating && foldBounds != null

        if (!shouldSeparate) {
            FullAdaptivePane(maxContentWidth = maxContentWidth, content = content)
            return@BoxWithConstraints
        }

        when (layoutInfo.foldOrientation) {
            AdaptiveFoldOrientation.Vertical -> {
                val foldStart = with(density) { foldBounds!!.left.toDp() }.coerceIn(0.dp, maxWidth)
                val foldEnd = with(density) { foldBounds.right.toDp() }.coerceIn(0.dp, maxWidth)
                val startPaneWidth = foldStart
                val endPaneWidth = (maxWidth - foldEnd).coerceAtLeast(0.dp)

                if (startPaneWidth <= 0.dp && endPaneWidth <= 0.dp) {
                    FullAdaptivePane(maxContentWidth = maxContentWidth, content = content)
                } else {
                    val useStartPane = startPaneWidth >= endPaneWidth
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
                val foldStart = with(density) { foldBounds!!.top.toDp() }.coerceIn(0.dp, maxHeight)
                val foldEnd = with(density) { foldBounds.bottom.toDp() }.coerceIn(0.dp, maxHeight)
                val topPaneHeight = foldStart
                val bottomPaneHeight = (maxHeight - foldEnd).coerceAtLeast(0.dp)

                if (topPaneHeight <= 0.dp && bottomPaneHeight <= 0.dp) {
                    FullAdaptivePane(maxContentWidth = maxContentWidth, content = content)
                } else {
                    val useTopPane = topPaneHeight >= bottomPaneHeight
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
