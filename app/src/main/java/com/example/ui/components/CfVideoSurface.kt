package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import livekit.org.webrtc.EglBase
import livekit.org.webrtc.RendererCommon
import livekit.org.webrtc.SurfaceViewRenderer
import livekit.org.webrtc.VideoTrack

@Composable
fun CfVideoSurface(
    videoTrack: VideoTrack,
    eglBaseContext: EglBase.Context,
    modifier: Modifier = Modifier,
    mirror: Boolean = false,
    fitContent: Boolean = false,
) {
    val context = LocalContext.current
    val renderer = remember(context, eglBaseContext) {
        SurfaceViewRenderer(context).apply {
            runCatching {
                init(eglBaseContext, null)
                setEnableHardwareScaler(true)
            }
        }
    }

    DisposableEffect(renderer, videoTrack, mirror, fitContent) {
        runCatching {
            renderer.setMirror(mirror)
            renderer.setScalingType(
                if (fitContent) {
                    RendererCommon.ScalingType.SCALE_ASPECT_FIT
                } else {
                    RendererCommon.ScalingType.SCALE_ASPECT_FILL
                },
            )
            videoTrack.addSink(renderer)
        }
        onDispose {
            runCatching { videoTrack.removeSink(renderer) }
        }
    }

    DisposableEffect(renderer) {
        onDispose {
            runCatching { renderer.release() }
        }
    }

    AndroidView(
        factory = { renderer },
        modifier = modifier,
    )
}
