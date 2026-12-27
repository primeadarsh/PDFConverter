package studio.glass.pdf

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable fun imageFor(sheet: Sheet, edge: Int): State<Result<Bitmap>?> =
    produceState<Result<Bitmap>?>(null, sheet, edge) {
        value = null
        value = withContext(Dispatchers.IO) {
            try { Result.success(Conversion.bitmap(sheet, edge)) }
            catch (e: Exception) { if (e is CancellationException) throw e; Result.failure(e) }
            catch (e: OutOfMemoryError) { Result.failure(e) }
        }
    }

@Composable fun Thumbnail(sheet: Sheet) {
    val loaded by imageFor(sheet, 220)
    Box(Modifier.size(66.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center) {
        loaded?.getOrNull()?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().padding(3.dp), contentScale = ContentScale.Fit) }
    }
}

@Composable fun EditorFrame(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f),style = MaterialTheme.typography.titleLarge)
                    TextButton(close) { Text("Close") }
                }
                content()
            }
        }
    }
}

@Composable fun CropEditor(sheet: Sheet, close: () -> Unit, apply: (Crop) -> Unit) {
    var left by rememberSaveable(sheet.file.path) { mutableFloatStateOf(sheet.crop.left) }
    var top by rememberSaveable(sheet.file.path) { mutableFloatStateOf(sheet.crop.top) }
    var right by rememberSaveable(sheet.file.path) { mutableFloatStateOf(sheet.crop.right) }
    var bottom by rememberSaveable(sheet.file.path) { mutableFloatStateOf(sheet.crop.bottom) }
    val original = remember(sheet) { sheet.copy(turns = 0, crop = Crop()) }
    val loaded by imageFor(original, 1200)
    EditorFrame("Crop page",close) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Adjust the four edges on the original. Rotation is applied afterward.",
                style = MaterialTheme.typography.bodyMedium)
            BoxWithConstraints(Modifier.fillMaxWidth().height(240.dp),contentAlignment = Alignment.Center) {
                val bmp = loaded?.getOrNull()
                if (bmp == null) {
                    Text(if (loaded == null) "Loading image…" else "Cannot read this image.")
                } else {
                    val ratio = bmp.width.toFloat() / bmp.height
                    val width = minOf(maxWidth, maxHeight * ratio)
                    Box(Modifier.size(width, width / ratio)) {
                        Image(bmp.asImageBitmap(), "Original image", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        Canvas(Modifier.fillMaxSize()) {
                            val x = left*size.width; val y = top*size.height
                            val r = right*size.width; val b = bottom*size.height
                            val shade = Color.Black.copy(.56f)
                            drawRect(shade, size = Size(size.width,y))
                            drawRect(shade,Offset(0f,b), Size(size.width,size.height-b))
                            drawRect(shade,Offset(0f,y), Size(x,b-y))
                            drawRect(shade,Offset(r,y), Size(size.width-r,b-y))
                            drawRect(Color.White,Offset(x,y),Size(r-x,b-y),style=Stroke(2.dp.toPx()))
                        }
                    }
                }
            }
            CropEdge("Left",left) { left = it.coerceAtMost(right - .05f).coerceAtLeast(0f) }
            CropEdge("Right",right) { right = it.coerceAtLeast(left + .05f).coerceAtMost(1f) }
            CropEdge("Top",top) { top = it.coerceAtMost(bottom - .05f).coerceAtLeast(0f) }
            CropEdge("Bottom",bottom) { bottom = it.coerceAtLeast(top + .05f).coerceAtMost(1f) }
            TextButton({ left=0f; top=0f; right=1f; bottom=1f }) { Text("Reset crop") }
        }
        PrimaryAction("Apply crop",loaded?.isSuccess == true) { apply(Crop(left,top,right,bottom)) }
    }
}

@Composable private fun CropEdge(label: String, value: Float, change: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(64.dp))
        Slider(value, change, Modifier.weight(1f))
        Text("${(value*100).toInt()}%",Modifier.width(46.dp),style=MaterialTheme.typography.labelMedium)
    }
}

@Composable fun DocumentPreview(file: File, close: () -> Unit) {
    var index by rememberSaveable(file.path) { mutableIntStateOf(0) }
    var count by rememberSaveable(file.path) { mutableIntStateOf(1) }
    EditorFrame(file.name,close) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val pixels = with(LocalDensity.current) { maxWidth.roundToPx().coerceIn(240,1500) }
            val result by produceState<Result<Pair<Bitmap,Int>>?>(null,file,index,pixels) {
                value = null
                value = withContext(Dispatchers.IO) { runCatching { Conversion.preview(file,index,pixels) } }
            }
            val page = result?.getOrNull()
            if (page == null) Text(if (result == null) "Rendering page…" else "Could not open this PDF.")
            else {
                LaunchedEffect(page.second) { count = page.second }
                Image(page.first.asImageBitmap(),"PDF page ${index+1}", Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            TextButton({index--},enabled=index>0) { Text("Previous") }
            Text("${index+1} / $count")
            TextButton({index++},enabled=index+1<count) { Text("Next") }
        }
    }
}