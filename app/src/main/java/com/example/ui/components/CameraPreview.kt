package com.example.ui.components

import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.VirtualBgMode
import com.example.model.VirtualBgPreset

@Composable
fun CameraPreviewSurface(
    camOn: Boolean,
    hasPermission: Boolean,
    useFrontCamera: Boolean,
    mirrorSelfView: Boolean,
    bgMode: VirtualBgMode,
    blurAmount: Float,
    bgPreset: VirtualBgPreset,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    if (!camOn || !hasPermission) return

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner, useFrontCamera) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var cameraProvider: ProcessCameraProvider? = null
        var isDisposed = false

        providerFuture.addListener({
            if (isDisposed) return@addListener
            runCatching {
                val provider = providerFuture.get()
                if (isDisposed) return@runCatching
                cameraProvider = provider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview)
            }
        }, executor)

        onDispose {
            isDisposed = true
            runCatching { cameraProvider?.unbindAll() }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = if (mirrorSelfView && useFrontCamera) -1f else 1f
                }
                .then(
                    if (bgMode == VirtualBgMode.BLUR) {
                        Modifier.blur((blurAmount * 0.25f).dp)
                    } else {
                        Modifier
                    },
                ),
        )
        if (bgMode == VirtualBgMode.IMAGE) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                bgPreset.primaryColor.copy(alpha = 0.22f),
                                Color.Transparent,
                                bgPreset.secondaryColor.copy(alpha = 0.28f),
                            ),
                        ),
                    )
                    .border(
                        width = 2.dp,
                        color = bgPreset.accentColor.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                    ),
            )
        }
        if (bgMode == VirtualBgMode.BLUR) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.08f)
                    .background(Color.White)
                    .clip(RoundedCornerShape(12.dp)),
            )
        }
    }
}
