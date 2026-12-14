package com.trackr.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import com.trackr.core.designsystem.theme.specs.ThemeSwitchStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

internal const val THEME_SNAPSHOT_OVERLAY_TAG = "theme_snapshot_overlay"

/**
 * 根级主题切换快照过渡容器：
 * - 业务状态已在仓库/ViewModel 立即更新，本容器仅在视觉层做最多 1 帧旧画面快照淡出，不阻塞任何业务写入；
 * - 遇到弱动效、`ThemeSwitchStyle.None`、原生视图活跃（[allowSnapshot] = false）或捕获失败/超时/低内存时，直接同步切换到新主题；
 * - 显式重抛 [CancellationException]，并在提交快照前校验协程仍活跃，防止连续切换时过期协程覆写状态；
 * - 动画结束、被打断或离组合时立即释放 [ImageBitmap] 引用，避免全屏快照长期驻留内存。
 */
@Composable
internal fun <T> ThemeTransitionHost(
    targetState: T,
    style: ThemeSwitchStyle,
    allowSnapshot: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    fadeDurationMillis: Int = 220,
    captureTimeoutMillis: Long = 150L,
    captureSnapshot: (suspend () -> ImageBitmap?)? = null,
    content: @Composable (T) -> Unit,
) {
    val canAnimate = style == ThemeSwitchStyle.SnapshotCrossfade &&
        allowSnapshot &&
        !reducedMotion &&
        fadeDurationMillis > 0

    var displayedState by remember { mutableStateOf(targetState) }
    var overlayBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    val overlayAlpha = remember { Animatable(0f) }
    // 只在切换时录制旧主题的一帧。平时不为滚动、轮询和其他动画录制全屏图层。
    val recording = if (canAnimate && displayedState != targetState && captureSnapshot == null) {
        remember(targetState) { CompletableDeferred<Unit>() }
    } else null
    val layer = if (recording != null) rememberGraphicsLayer() else null

    DisposableEffect(Unit) {
        onDispose { overlayBitmap = null }
    }

    // 不可安全捕获或弱动效时，在同一帧立即同步显示最新主题并释放快照，不等待 LaunchedEffect
    if (!canAnimate) {
        if (overlayBitmap != null) overlayBitmap = null
        if (displayedState != targetState) displayedState = targetState
    }

    LaunchedEffect(targetState, canAnimate) {
        if (displayedState == targetState) return@LaunchedEffect
        if (!canAnimate) {
            overlayBitmap = null
            displayedState = targetState
            return@LaunchedEffect
        }
        val captured = try {
            withTimeoutOrNull(captureTimeoutMillis) {
                if (captureSnapshot != null) captureSnapshot() else {
                    recording?.await()
                    layer?.toImageBitmap()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 捕获阶段失败（含低内存 OOM）直接降级为无快照切换，不阻塞新主题展示
            null
        }
        if (!isActive) return@LaunchedEffect
        if (captured == null) {
            overlayBitmap = null
            displayedState = targetState
            return@LaunchedEffect
        }
        try {
            overlayBitmap = captured
            overlayAlpha.snapTo(1f)
            displayedState = targetState
            overlayAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = fadeDurationMillis),
            )
        } finally {
            overlayBitmap = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        val captureModifier = if (recording != null && layer != null) {
            Modifier.drawWithContent {
                if (!recording.isCompleted) {
                    layer.record { this@drawWithContent.drawContent() }
                    recording.complete(Unit)
                }
                drawLayer(layer)
            }
        } else Modifier
        Box(Modifier.fillMaxSize().then(captureModifier)) {
            content(displayedState)
        }

        val snapshot = overlayBitmap
        if (snapshot != null) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(THEME_SNAPSHOT_OVERLAY_TAG)
                    .graphicsLayer { alpha = overlayAlpha.value }
            ) {
                val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                drawImage(image = snapshot, dstSize = dstSize)
            }
        }
    }
}
