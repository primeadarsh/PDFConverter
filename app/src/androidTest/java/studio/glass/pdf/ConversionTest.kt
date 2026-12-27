package studio.glass.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConversionTest {
    @Test fun cropRotateReorderExportAndReopen() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val dir = File(cache, UUID.randomUUID().toString()).apply { mkdirs() }
        try {
            fun sample(name: String, background: Int, stripe: Boolean = false): Sheet {
                val bitmap = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(background)
                if (stripe) Canvas(bitmap).drawRect(0f, 0f, 40f, 40f, Paint().apply { color = Color.RED })
                val file = File(dir, name)
                file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                bitmap.recycle()
                return Sheet(file,name)
            }
            val blue = sample("blue.png",Color.BLUE)
            val split = sample("split.png",Color.GREEN,true)
            val yellow = sample("yellow.png",Color.YELLOW)
            val rotated = split.copy(turns=1)
            val cropped = split.copy(crop=Crop(0.5f,0f,1f,1f))
            val edits = Conversion.bitmap(rotated,200)
            assertEquals(40,edits.width)
            assertEquals(80,edits.height)
            assertEquals(Color.RED,edits.getPixel(20,10))
            assertEquals(Color.GREEN,edits.getPixel(20,70))
            edits.recycle()
            val progress = mutableListOf<Int>()
            val order = listOf(cropped,yellow,blue)
            val output = Conversion.write(order,Paper.A4,Quality.STANDARD,true,dir,"Assignment 2") { progress.add(it) }
            assertEquals("Assignment 2.pdf",output.name)
            assertEquals(listOf(1,2,3),progress)
            for ((i, expected) in listOf(Color.GREEN,Color.YELLOW,Color.BLUE).withIndex()) {
                val (image,count) = Conversion.preview(output,i,600)
                assertEquals(3,count)
                val actual=image.getPixel(image.width/2,image.height/2)
                assertTrue(kotlin.math.abs(Color.red(expected)-Color.red(actual))<12)
                assertTrue(kotlin.math.abs(Color.green(expected)-Color.green(actual))<12)
                assertTrue(kotlin.math.abs(Color.blue(expected)-Color.blue(actual))<12)
                assertEquals(Color.WHITE,image.getPixel(2,2))
                image.recycle()
            }
            val second = Conversion.write(listOf(rotated,blue,cropped),Paper.IMAGE,Quality.COMPACT,false,dir,"Assignment 2") {}
            assertEquals("Assignment 2 (2).pdf",second.name)
            val fitted = Conversion.preview(second,0,400).first
            assertEquals(fitted.width*2,fitted.height)
            assertTrue(Color.red(fitted.getPixel(2,2)) > 235)
            assertTrue(Color.green(fitted.getPixel(fitted.width-3,fitted.height-3)) > 110)
            fitted.recycle()
            val (landscape, borderlessCount) = Conversion.preview(second,1,400)
            assertEquals(3,borderlessCount)
            assertEquals(landscape.height*2,landscape.width)
            for (x in listOf(2,landscape.width-3)) for (y in listOf(2,landscape.height-3)) {
                val pixel = landscape.getPixel(x,y)
                assertTrue(Color.blue(pixel)>235 && Color.red(pixel)<20 && Color.green(pixel)<20)
            }
            landscape.recycle()
            val square = Conversion.preview(second,2,400).first
            assertEquals(square.width,square.height)
            for (x in listOf(2,square.width-3)) for (y in listOf(2,square.height-3)) {
                val pixel = square.getPixel(x,y)
                assertTrue(Color.green(pixel)>235 && Color.red(pixel)<20 && Color.blue(pixel)<20)
            }
            square.recycle()
            assertFalse(dir.listFiles().orEmpty().any { it.extension == "part" })
        } finally { dir.deleteRecursively() }
    }
}