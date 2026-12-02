package com.koodo.webly.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.koodo.webly.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Loads a picked image, downscaled so huge photos don't exhaust memory. */
fun decodePickedImage(context: Context, uri: Uri, maxSide: Int = 2048): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val s = max(info.size.width, info.size.height)
            if (s > maxSide) {
                val f = maxSide.toFloat() / s
                decoder.setTargetSize((info.size.width * f).roundToInt(), (info.size.height * f).roundToInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }
}.getOrNull()

/** Square crop: pinch to zoom and drag to choose the visible area. */
@Composable
fun CropDialog(source: Bitmap, onDismiss: () -> Unit, onCropped: (Bitmap) -> Unit) {
    val image = remember(source) { source.asImageBitmap() }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    fun baseScale(): Float = if (viewport.width == 0) 1f else viewport.width.toFloat() / min(source.width, source.height)
    fun clamp(o: Offset, z: Float): Offset {
        val s = baseScale() * z
        val maxX = max(0f, (source.width * s - viewport.width) / 2f)
        val maxY = max(0f, (source.height * s - viewport.height) / 2f)
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.crop_icon)) },
        text = {
            Column {
                Text(stringResource(R.string.crop_hint), style = MaterialTheme.typography.bodySmall)
                Box(
                    Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clipToBounds()
                        .border(2.dp, MaterialTheme.colorScheme.primary)
                        .onSizeChanged { viewport = it }
                        .pointerInput(source) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                zoom = (zoom * gestureZoom).coerceIn(1f, 6f)
                                offset = clamp(offset + pan, zoom)
                            }
                        },
                ) {
                    Canvas(Modifier.matchParentSize()) {
                        val s = baseScale() * zoom
                        val w = source.width * s
                        val h = source.height * s
                        val left = (size.width - w) / 2f + offset.x
                        val top = (size.height - h) / 2f + offset.y
                        drawImage(
                            image,
                            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val s = baseScale() * zoom
                val side = (viewport.width / s).roundToInt().coerceIn(1, min(source.width, source.height))
                val cx = source.width / 2f - offset.x / s
                val cy = source.height / 2f - offset.y / s
                val x = (cx - side / 2f).roundToInt().coerceIn(0, source.width - side)
                val y = (cy - side / 2f).roundToInt().coerceIn(0, source.height - side)
                onCropped(Bitmap.createBitmap(source, x, y, side, side))
            }) { Text(stringResource(R.string.use_image)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
