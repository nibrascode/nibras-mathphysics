package com.nibrascode.mathphysics.ui.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.ui.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min

private fun loadBitmap(ctx: Context, uri: Uri, maxSide: Int = 2048): Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    if (opts.outWidth <= 0) return null
    var sample = 1
    while (max(opts.outWidth, opts.outHeight) / sample > maxSide) sample *= 2
    val o2 = BitmapFactory.Options().apply { inSampleSize = sample }
    return ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) }
}

private suspend fun recognize(bmp: Bitmap): String = suspendCancellableCoroutine { cont ->
    val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    client.process(InputImage.fromBitmap(bmp, 0))
        .addOnSuccessListener { cont.resume(it.text); client.close() }
        .addOnFailureListener { cont.resumeWithException(it); client.close() }
}

/** Light clean-up of OCR output for math: unicode operators to parser syntax. */
fun normalizeOcr(s: String): String = s.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n") { l ->
    l.replace('×', '*').replace('·', '*').replace('÷', '/').replace('−', '-').replace('–', '-').replace("²", "^2").replace("³", "^3")
        .replace("√(", "sqrt(").replace(Regex("√([0-9A-Za-z.]+)"), "sqrt($1)")
}

@Composable
fun ScanScreen() {
    val ctx = LocalContext.current
    val res = LocalResources.current
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var crop by remember { mutableStateOf(Rect(0.05f, 0.25f, 0.95f, 0.75f)) } // fractions of the image
    var text by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val photoFile = remember { File(ctx.cacheDir, "scans").apply { mkdirs() }.let { File(it, "scan.jpg") } }
    val photoUri = remember { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", photoFile) }
    fun load(uri: Uri) {
        val b = try { loadBitmap(ctx, uri) } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
        if (b != null) { bitmap = b; text = ""; error = null } else error = res.getString(R.string.scan_none)
    }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) load(photoUri) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) load(uri) }
    ToolScaffold(stringResource(R.string.scan_title)) {
        Text(stringResource(R.string.scan_note), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { try { take.launch(photoUri) } catch (_: android.content.ActivityNotFoundException) { error = res.getString(R.string.scan_no_camera) } }) {
                Icon(Icons.Default.PhotoCamera, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.scan_take)) }
            OutlinedButton(onClick = { try { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (_: android.content.ActivityNotFoundException) { error = res.getString(R.string.scan_none) } }) {
                Icon(Icons.Default.Image, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.scan_pick)) }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        bitmap?.let { bmp ->
            Text(stringResource(R.string.scan_crop_hint), style = MaterialTheme.typography.bodySmall)
            CropView(bmp, crop) { crop = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { try { bitmap = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(90f) }, true) } catch (_: OutOfMemoryError) { error = res.getString(R.string.scan_none) } }) {
                    Icon(Icons.Default.RotateRight, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.scan_rotate)) }
                Button(enabled = !busy, onClick = {
                    busy = true; error = null
                    scope.launch {
                        try {
                            val cropped = withContext(Dispatchers.Default) {
                                val l = (crop.left * bmp.width).toInt().coerceIn(0, bmp.width - 1); val t = (crop.top * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                                val w = ((crop.right - crop.left) * bmp.width).toInt().coerceIn(1, bmp.width - l); val h = ((crop.bottom - crop.top) * bmp.height).toInt().coerceIn(1, bmp.height - t)
                                Bitmap.createBitmap(bmp, l, t, w, h)
                            }
                            val raw = recognize(cropped)
                            text = normalizeOcr(raw)
                            if (text.isBlank()) error = res.getString(R.string.scan_none)
                        } catch (e: Exception) { error = res.getString(R.string.scan_none) } catch (e: OutOfMemoryError) { error = res.getString(R.string.scan_none) }
                        busy = false
                    }
                }) { Icon(Icons.Default.DocumentScanner, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.scan_recognize)) }
            }
            if (busy) Row { CircularProgressIndicator(Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.scan_working)) }
        }
        if (text.isNotEmpty() || bitmap != null) {
            ExprField(text, { text = it }, stringResource(R.string.scan_result), singleLine = false, minLines = 2)
            if (text.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val first = text.lines().first { it.isNotBlank() }
                Button(onClick = { env.navigate("math/equation?q=" + Uri.encode(first)) }) { Text(stringResource(R.string.scan_send_solver)) }
                OutlinedButton(onClick = { env.navigate("math/simplify?q=" + Uri.encode(first)) }) { Text(stringResource(R.string.scan_send_calc)) }
            }
        }
    }
}

@Composable
private fun CropView(bmp: Bitmap, crop: Rect, onCrop: (Rect) -> Unit) {
    val img = remember(bmp) { bmp.asImageBitmap() }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val ratio = bmp.width.toFloat() / bmp.height
    val cropState = rememberUpdatedState(crop)
    Box(Modifier.fillMaxWidth().aspectRatio(ratio.coerceIn(0.3f, 3f)).onSizeChanged { box = it }) {
        Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(Modifier.fillMaxSize().pointerInput(bmp) {
            var corner = -1
            detectDragGestures(onDragStart = { p ->
                val c = cropState.value
                val pts = listOf(Offset(c.left, c.top), Offset(c.right, c.top), Offset(c.left, c.bottom), Offset(c.right, c.bottom)).map { Offset(it.x * size.width, it.y * size.height) }
                corner = pts.indices.minByOrNull { (pts[it] - p).getDistance() }?.takeIf { (pts[it] - p).getDistance() < 120f } ?: 4
            }) { ch, d ->
                ch.consume()
                val c = cropState.value; val dx = d.x / size.width; val dy = d.y / size.height
                val n = when (corner) {
                    0 -> c.copy(left = (c.left + dx).coerceIn(0f, c.right - 0.05f), top = (c.top + dy).coerceIn(0f, c.bottom - 0.05f))
                    1 -> c.copy(right = (c.right + dx).coerceIn(c.left + 0.05f, 1f), top = (c.top + dy).coerceIn(0f, c.bottom - 0.05f))
                    2 -> c.copy(left = (c.left + dx).coerceIn(0f, c.right - 0.05f), bottom = (c.bottom + dy).coerceIn(c.top + 0.05f, 1f))
                    3 -> c.copy(right = (c.right + dx).coerceIn(c.left + 0.05f, 1f), bottom = (c.bottom + dy).coerceIn(c.top + 0.05f, 1f))
                    else -> { val ddx = dx.coerceIn(-c.left, 1 - c.right); val ddy = dy.coerceIn(-c.top, 1 - c.bottom); c.translate(ddx, ddy) }
                }
                onCrop(n)
            }
        }) {
            val r = Rect(crop.left * size.width, crop.top * size.height, crop.right * size.width, crop.bottom * size.height)
            val dim = Color.Black.copy(alpha = 0.45f)
            drawRect(dim, Offset.Zero, Size(size.width, r.top)); drawRect(dim, Offset(0f, r.bottom), Size(size.width, size.height - r.bottom))
            drawRect(dim, Offset(0f, r.top), Size(r.left, r.height)); drawRect(dim, Offset(r.right, r.top), Size(size.width - r.right, r.height))
            drawRect(Color.White, r.topLeft, r.size, style = Stroke(3f))
            listOf(r.topLeft, r.topRight, r.bottomLeft, r.bottomRight).forEach { drawCircle(Color(0xFFE8B23A), 14f, it) }
        }
    }
}
