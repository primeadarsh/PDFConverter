package studio.glass.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class Crop(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f)
data class Sheet(val file: File, val label: String, val turns: Int = 0, val crop: Crop = Crop())
enum class Paper(val label: String) { A4("A4"), LETTER("US Letter"), IMAGE("Fit image") }
enum class Quality(val label: String, val edge: Int, val jpeg: Int) {
    COMPACT("Compact", 1280, 68), STANDARD("Standard", 2200, 85), HIGH("High", 3400, 94)
}

object Conversion {
    // ImageDecoder applies the source's camera orientation before manual edits.
    fun bitmap(sheet: Sheet, longEdge: Int): Bitmap {
        val source = ImageDecoder.decodeBitmap(ImageDecoder.createSource(sheet.file)) { decoder, info, _ ->
            val ratio = minOf(1.0, longEdge.toDouble() / max(info.size.width, info.size.height))
            decoder.setTargetSize(max(1, (info.size.width * ratio).roundToInt()), max(1, (info.size.height * ratio).roundToInt()))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
        }
        try {
            val c = sheet.crop
            val x = (c.left * source.width).roundToInt().coerceIn(0, source.width - 1)
            val y = (c.top * source.height).roundToInt().coerceIn(0, source.height - 1)
            val box = Rect(x, y, (c.right * source.width).roundToInt().coerceIn(x+1, source.width),
                (c.bottom * source.height).roundToInt().coerceIn(y+1, source.height))
            val w = box.width()
            val h = box.height()
            val swap = sheet.turns % 2 == 1
            val result = Bitmap.createBitmap(if (swap) h else w, if (swap) w else h, Bitmap.Config.ARGB_8888)
            Canvas(result).apply {
                drawColor(Color.WHITE)
                when (sheet.turns) {
                    1 -> translate(h.toFloat(), 0f)
                    2 -> translate(w.toFloat(), h.toFloat())
                    3 -> translate(0f, w.toFloat())
                }
                rotate(sheet.turns * 90f)
                drawBitmap(source, box, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            return result
        } finally {
            source.recycle()
        }
    }

    fun write(pages: List<Sheet>, paper: Paper, quality: Quality, margin: Boolean,
              directory: File, name: String, progress: (Int) -> Unit): File {
        directory.mkdirs()
        val target = uniqueFile(directory, name)
        val partial = File(directory, "." + UUID.randomUUID() + ".part")
        val jpeg = File.createTempFile("page-", ".part", directory)
        try {
            JpegPdfWriter(partial, pages.size).use { writer ->
                pages.forEachIndexed { i, sheet ->
                    progress(i + 1)
                    val image = bitmap(sheet, quality.edge)
                    try {
                        jpeg.outputStream().use { check(image.compress(Bitmap.CompressFormat.JPEG, quality.jpeg, it)) }
                        val inset = if (margin) 18.0 else 0.0
                        val (w, h) = when (paper) {
                            Paper.A4 -> 595.28 to 841.89
                            Paper.LETTER -> 612.0 to 792.0
                            Paper.IMAGE -> {
                                val scale = 720.0 / max(image.width, image.height)
                                (image.width * scale + 2 * inset) to (image.height * scale + 2 * inset)
                            }
                        }
                        writer.add(jpeg, image.width, image.height, w, h, inset)
                    } finally { image.recycle() }
                }
                writer.finish()
            }
            check(!target.exists() && partial.renameTo(target)) { "Could not save the finished PDF." }
            return target
        } finally { partial.delete(); jpeg.delete() }
    }

    fun filename(input: String): String {
        val stem = input.trim().removeSuffixIgnoreCase(".pdf").trim().trim('.').trim()
        require(stem.isNotBlank() && stem.none { it.code < 32 || it in "/\\:*?\"<>|" } &&
            stem.toByteArray().size <= 180) { "Enter a shorter filename without special characters." }
        return "$stem.pdf"
    }

    private fun String.removeSuffixIgnoreCase(suffix: String) = if (endsWith(suffix, true)) dropLast(suffix.length) else this

    private fun uniqueFile(dir: File, requested: String): File {
        val base = filename(requested).dropLast(4)
        var target = File(dir, "$base.pdf")
        var n = 2
        while (target.exists()) target = File(dir, "$base (${n++}).pdf")
        return target
    }

    fun preview(file: File, index: Int, width: Int): Pair<Bitmap, Int> {
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        descriptor.use {
            PdfRenderer(it).use { pdf ->
                pdf.openPage(index).use { page ->
                    val scale = minOf(width.toDouble() / page.width.coerceAtLeast(1), 1800.0 / max(page.width, page.height).coerceAtLeast(1))
                    val image = Bitmap.createBitmap(max(1, (page.width * scale).roundToInt()),
                        max(1, (page.height * scale).roundToInt()), Bitmap.Config.ARGB_8888)
                    image.eraseColor(Color.WHITE)
                    page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return image to pdf.pageCount
                }
            }
        }
    }
}