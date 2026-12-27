package studio.glass.pdf

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class StudioModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("studio", Context.MODE_PRIVATE).apply {
        // Upgrade the old A4/margin defaults once; preserve later layout choices.
        if (!getBoolean("borderless_defaults_v1", false)) {
            edit().putString("paper", Paper.IMAGE.name).putBoolean("margin", false)
                .putBoolean("borderless_defaults_v1", true).apply()
        }
    }
    private val originals = File(app.filesDir, "draft").apply { mkdirs() }
    private val documents = File(app.filesDir, "documents").apply { mkdirs() }
    private val resolver = app.contentResolver

    var pages by mutableStateOf(listOf<Sheet>()); private set
    var history by mutableStateOf(listOf<File>()); private set
    var name by mutableStateOf(prefs.getString("name", "My document") ?: "My document"); private set
    var paper by mutableStateOf(Paper.valueOf(prefs.getString("paper", "IMAGE") ?: "IMAGE")); private set
    var quality by mutableStateOf(Quality.valueOf(prefs.getString("quality", "STANDARD") ?: "STANDARD")); private set
    var margin by mutableStateOf(prefs.getBoolean("margin", false)); private set
    var busy by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null); private set
    var completed by mutableStateOf<File?>(null); private set
    var removed by mutableStateOf<Pair<Int, Sheet>?>(null); private set

    init {
        val arr = JSONArray(prefs.getString("pages", "[]") ?: "[]")
        pages = buildList {
            for (i in 0 until arr.length()) {
                val row = arr.getJSONObject(i)
                val file = File(originals, row.getString("id"))
                if (file.isFile) add(Sheet(file, row.getString("label"), row.getInt("turns"),
                    Crop(row.getDouble("l").toFloat(), row.getDouble("t").toFloat(),
                        row.getDouble("r").toFloat(), row.getDouble("b").toFloat())))
            }
        }
        val keep = pages.map { it.file.name }.toSet()
        originals.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
        documents.listFiles()?.filter { it.extension == "part" }?.forEach { it.delete() }
        refresh()
    }

    private fun store(list: List<Sheet>) {
        pages = list
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.file.name).put("label", it.label).put("turns", it.turns)
                .put("l", it.crop.left.toDouble()).put("t", it.crop.top.toDouble())
                .put("r", it.crop.right.toDouble()).put("b", it.crop.bottom.toDouble()))
        }
        prefs.edit().putString("pages", arr.toString()).apply()
    }

    fun configure(label: String = name, size: Paper = paper, detail: Quality = quality, inset: Boolean = margin) {
        name = label; paper = size; quality = detail; margin = inset
        prefs.edit().putString("name", label).putString("paper", size.name)
            .putString("quality", detail.name).putBoolean("margin", inset).apply()
    }

    private fun runTask(status: String, task: suspend () -> Unit) {
        if (busy != null) return
        busy = status
        viewModelScope.launch {
            try { task() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { notify(e.localizedMessage ?: "The operation could not finish.") }
            catch (e: OutOfMemoryError) { notify("This image needs more memory. Try Compact quality or a smaller image.") }
            finally { busy = null }
        }
    }

    fun importImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val newPages = mutableListOf<Sheet>()
        runTask("Reading images…") {
            var skipped = 0
            uris.forEachIndexed { i, uri ->
                busy = "Reading image ${i + 1} of ${uris.size}…"
                val sheet = withContext(Dispatchers.IO) {
                    val file = File(originals, UUID.randomUUID().toString())
                    try {
                        val label = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Image ${i + 1}"
                        val input = resolver.openInputStream(uri) ?: error("Image unavailable")
                        input.use { source -> file.outputStream().use { target -> source.copyTo(target) } }
                        Sheet(file, label).also { Conversion.bitmap(it, 96).recycle() }
                    } catch (e: Exception) { file.delete(); null }
                }
                if (sheet != null) newPages.add(sheet) else skipped++
            }
            store(pages + newPages)
            if (skipped > 0) notify("Added ${newPages.size}. Could not read $skipped image(s).")
        }
    }

    fun move(id: File, delta: Int) {
        val index = pages.indexOfFirst { it.file == id }
        val destination = index + delta
        if (index < 0 || destination !in pages.indices || busy != null) return
        store(pages.toMutableList().apply { add(destination, removeAt(index)) })
    }

    fun edit(sheet: Sheet) {
        if (busy == null) store(pages.map { if (it.file == sheet.file) sheet else it })
    }

    fun remove(sheet: Sheet) {
        if (busy != null) return
        removed?.second?.file?.delete()
        removed = pages.indexOf(sheet) to sheet
        store(pages - sheet)
    }

    fun undo() {
        val item = removed ?: return
        store(pages.toMutableList().apply { add(item.first.coerceIn(0, size), item.second) })
        removed = null
    }

    fun newDraft() {
        if (busy != null) return
        val old = pages
        store(emptyList())
        old.forEach { it.file.delete() }
        removed?.second?.file?.delete()
        removed = null
        configure(label = "My document")
    }

    private fun refresh() {
        history = documents.listFiles()?.filter { it.isFile && it.extension == "pdf" }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
    }

    fun convert() {
        if (pages.isEmpty()) return
        val input = pages.toList()
        val title = name
        val size = paper
        val detail = quality
        val inset = margin
        runTask("Preparing PDF…") {
            val result = withContext(Dispatchers.IO) {
                Conversion.write(input, size, detail, inset, documents, title) { page ->
                    viewModelScope.launch(Dispatchers.Main.immediate) { if (busy != null) busy = "Creating page $page of ${input.size}…" }
                }
            }
            refresh(); completed = result
        }
    }

    fun saveCopy(file: File, uri: Uri) = runTask("Saving copy…") {
        withContext(Dispatchers.IO) {
            val target = resolver.openOutputStream(uri, "wt") ?: error("Cannot open the selected location.")
            target.use { output -> file.inputStream().use { it.copyTo(output) } }
        }
        notify("Saved a copy of ${file.name}.")
    }

    fun rename(file: File, title: String) = runTask("Renaming…") {
        val target = File(documents, Conversion.filename(title))
        if (file != target) {
            require(!target.exists()) { "A PDF already has that name." }
            check(file.renameTo(target)) { "Could not rename this PDF." }
        }
        refresh()
    }

    fun delete(file: File) = runTask("Deleting…") {
        check(file.delete()) { "Could not delete this PDF." }
        refresh()
    }

    fun dismissCompleted() { completed = null }
    fun notify(text: String?) { message = text }
}