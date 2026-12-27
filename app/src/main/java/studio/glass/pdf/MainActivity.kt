package studio.glass.pdf

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { StudioTheme { Studio() } }
    }
}

private fun share(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(file.name,uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send,"Share PDF"))
}

@Composable fun Studio(vm: StudioModel = viewModel()) {
    var tab by rememberSaveable { mutableStateOf("Create") }
    var cropId by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    var rename by rememberSaveable { mutableStateOf<String?>(null) }
    var delete by rememberSaveable { mutableStateOf<String?>(null) }
    var copy by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { vm.importImages(it) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val file = copy?.let(::File)
        copy = null
        if (uri != null && file != null) vm.saveCopy(file,uri)
    }
    val context = LocalContext.current
    val snacks = remember { SnackbarHostState() }
    val selectImages = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val saveCopy: (File) -> Unit = { file -> copy = file.path; save.launch(file.name) }
    val shareFile: (File) -> Unit = { file ->
        try { share(context,file) } catch (e: Exception) { vm.notify("Could not open the share sheet.") }
    }
    LaunchedEffect(vm.message) { vm.message?.let { snacks.showSnackbar(it); vm.notify(null) } }
    BackHandler(enabled = tab == "History" && vm.busy == null) { tab = "Create" }

    Backdrop {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal=16.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max=680.dp).fillMaxWidth().padding(vertical=14.dp),
                verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Image(androidx.compose.ui.res.painterResource(R.drawable.ic_converter),null,Modifier.size(32.dp))
                Text("PDF Converter",fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.titleMedium)
            }
            Box(Modifier.widthIn(max=680.dp).weight(1f).fillMaxWidth()) {
                AnimatedContent(tab, label="Workspace tab") { current ->
                    if (current == "Create") Draft(vm,selectImages,{cropId=it.file.path},{confirmReset=true})
                    else History(vm.history, {preview=it.path}, saveCopy, shareFile,
                        {rename=it.path},{delete=it.path},{tab="Create"})
                }
            }
            Box(Modifier.widthIn(max=680.dp)) { SnackbarHost(snacks) }
            val pill = RoundedCornerShape(32.dp)
            Row(Modifier.padding(vertical=8.dp).widthIn(max=360.dp).fillMaxWidth().clip(pill)
                .background(MaterialTheme.colorScheme.surface.copy(.78f))
                .border(1.dp,Color.White.copy(.45f),pill).padding(5.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf("Create","History").forEach { value ->
                    val selected = value == tab
                    Surface(onClick={tab=value},modifier=Modifier.weight(1f),
                        shape=pill,color=if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent) {
                        Box(Modifier.heightIn(min=46.dp),contentAlignment=Alignment.Center) {
                            Text(value,fontWeight=if(selected) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
    vm.pages.find { it.file.path == cropId }?.let { sheet ->
        CropEditor(sheet,{cropId=null}) { vm.edit(sheet.copy(crop=it)); cropId=null }
    }
    preview?.let { DocumentPreview(File(it)) { preview=null } }
    rename?.let { path ->
        val file = File(path)
        var text by rememberSaveable(path) { mutableStateOf(file.nameWithoutExtension) }
        AlertDialog(onDismissRequest={rename=null},title={Text("Rename PDF")},text={
            OutlinedTextField(text,{text=it},singleLine=true,label={Text("Filename")})
        },confirmButton={TextButton({vm.rename(file,text); rename=null},enabled=text.isNotBlank()){Text("Rename")}},
            dismissButton={TextButton({rename=null}){Text("Cancel")}})
    }
    delete?.let { path ->
        Confirm("Delete this PDF?","“${File(path).name}” will be removed from this app. Copies saved elsewhere are kept.",
            "Delete",{delete=null}) { vm.delete(File(path)); delete=null }
    }
    if(confirmReset) Confirm("Clear this draft?","This removes the selected pages and their edits. Saved PDFs stay in History.",
        "Clear draft",{confirmReset=false}) {vm.newDraft(); confirmReset=false}
    vm.completed?.let { file ->
        AlertDialog(onDismissRequest={vm.dismissCompleted()},title={Text("PDF ready")},text={
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("${file.name} is saved in History.")
                PrimaryAction("Save a copy to device") { vm.dismissCompleted(); saveCopy(file) }
                OutlinedButton({vm.dismissCompleted(); shareFile(file)},Modifier.fillMaxWidth()) {Text("Share PDF")}
            }
        },confirmButton={TextButton({vm.dismissCompleted(); preview=file.path}){Text("Preview")}},
            dismissButton={TextButton({vm.dismissCompleted(); tab="History"}){Text("History")}})
    }
    vm.busy?.let { label ->
        AlertDialog(onDismissRequest={},title={Text(label)},text={LinearProgressIndicator(Modifier.fillMaxWidth())},
            confirmButton={},properties=androidx.compose.ui.window.DialogProperties(dismissOnBackPress=false,dismissOnClickOutside=false))
    }
}

@Composable private fun Confirm(title:String, body:String, action:String, close:()->Unit, proceed:()->Unit) {
    AlertDialog(onDismissRequest=close,title={Text(title)},text={Text(body)},
        confirmButton={TextButton(proceed){Text(action)}},dismissButton={TextButton(close){Text("Cancel")}})
}

@Composable private fun Draft(vm:StudioModel, pick:()->Unit, crop:(Sheet)->Unit, reset:()->Unit) {
    var settings by rememberSaveable { mutableStateOf(false) }
    val pages = vm.pages
    LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=10.dp)) {
        item {
            Text("Create a PDF",style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold)
        }
        if (pages.isEmpty()) item {
            GlassCard(Modifier.fillMaxWidth()) {
                PageIllustration()
                Text("Images to PDF",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold)
                Text("Choose photos or screenshots. Each image becomes one page.",color=MaterialTheme.colorScheme.onSurfaceVariant)
                PrimaryAction("Choose images",click=pick)
            }
        } else {
            item {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("${pages.size} " + if(pages.size==1) "page" else "pages",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    TextButton(pick){Text("Add images")}
                    TextButton(reset){Text("Clear")}
                }
            }
            itemsIndexed(pages,key={_,s->s.file.name}) { index,sheet ->
                var menu by remember { mutableStateOf(false) }
                var dragging by remember { mutableStateOf(false) }
                GlassCard(Modifier.fillMaxWidth().animateContentSize()) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.clickable { crop(sheet) }) { Thumbnail(sheet) }
                        Column(Modifier.weight(1f).pointerInput(sheet.file,index,pages.size) {
                            var dy=0f
                            detectDragGesturesAfterLongPress(onDragStart={dy=0f; dragging=true},
                                onDragCancel={dragging=false},onDragEnd={
                                    dragging=false
                                    val distance=(dy/94.dp.toPx()).roundToInt().coerceIn(-index,pages.lastIndex-index)
                                    if(distance!=0) vm.move(sheet.file,distance)
                                }) { change,amount -> change.consume(); dy+=amount.y }
                        }) {
                            Text(if(dragging) "Release to move" else "Page ${index+1}",fontWeight=FontWeight.SemiBold)
                            Text(sheet.label,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                        }
                        Box {
                            TextButton({menu=true}){Text("Edit")}
                            DropdownMenu(menu,{menu=false}) {
                                MenuAction("Crop", {menu=false; crop(sheet)})
                                MenuAction("Rotate 90°", {menu=false; vm.edit(sheet.copy(turns=(sheet.turns+1)%4))})
                                MenuAction("Move up",{menu=false; vm.move(sheet.file,-1)},index>0)
                                MenuAction("Move down",{menu=false; vm.move(sheet.file,1)},index<pages.lastIndex)
                                MenuAction("Remove",{menu=false; vm.remove(sheet)})
                            }
                        }
                    }
                }
            }
        }
        if(vm.removed!=null) item {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Page removed",Modifier.weight(1f))
                TextButton({vm.undo()}){Text("Undo")}
            }
        }
        if(pages.isNotEmpty()) item {
            GlassCard(Modifier.fillMaxWidth()) {
                OutlinedTextField(vm.name,{vm.configure(label=it)},Modifier.fillMaxWidth(),singleLine=true,
                    label={Text("PDF filename")},suffix={Text(".pdf")})
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PDF settings",fontWeight=FontWeight.SemiBold)
                        Text("${vm.paper.label} · ${if (vm.paper == Paper.IMAGE && !vm.margin) "Borderless · " else ""}${vm.quality.label}",style=MaterialTheme.typography.bodySmall)
                    }
                    TextButton({settings=!settings}){Text(if(settings) "Hide" else "Change")}
                }
                AnimatedVisibility(settings) {
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Choice("Page size",vm.paper.label,Paper.entries.map {it.label}) { value->vm.configure(size=Paper.entries.first{it.label==value}) }
                        Choice("Quality",vm.quality.label,Quality.entries.map {it.label}) { value->vm.configure(detail=Quality.entries.first{it.label==value}) }
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("White margins",Modifier.weight(1f)); Switch(vm.margin,{vm.configure(inset=it)})
                        }
                    }
                }
                PrimaryAction("Create PDF",vm.name.isNotBlank(),vm::convert)
            }
        }
    }
}

@Composable private fun MenuAction(label:String, click:()->Unit, enabled:Boolean=true) {
    DropdownMenuItem(text={Text(label)},onClick=click,enabled=enabled)
}

@Composable private fun Choice(title:String,value:String,options:List<String>,change:(String)->Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f))
        Box {
            OutlinedButton({open=true}) { Text(value) }
            DropdownMenu(open,{open=false}) {
                options.forEach { MenuAction(it,{change(it); open=false}) }
            }
        }
    }
}

@Composable private fun History(files:List<File>, preview:(File)->Unit, save:(File)->Unit, share:(File)->Unit,
                                rename:(File)->Unit,delete:(File)->Unit,create:()->Unit) {
    val context=LocalContext.current
    LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=10.dp)) {
        item { Text("History",style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold) }
        if(files.isEmpty()) item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("No saved PDFs yet",style=MaterialTheme.typography.titleLarge)
                Text("Your converted documents will appear here.")
                PrimaryAction("Create a PDF",click=create)
            }
        }
        items(files,key={it.path}) { file ->
            var open by remember { mutableStateOf(false) }
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable {preview(file)}.padding(vertical=6.dp)) {
                        Text(file.name,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(Date(file.lastModified()))+
                            " · "+android.text.format.Formatter.formatShortFileSize(context,file.length()),style=MaterialTheme.typography.bodySmall)
                    }
                    Box {
                        TextButton({open=true}){Text("Actions")}
                        DropdownMenu(open,{open=false}) {
                            MenuAction("Preview",{open=false; preview(file)})
                            MenuAction("Save a copy",{open=false; save(file)})
                            MenuAction("Share",{open=false; share(file)})
                            MenuAction("Rename",{open=false; rename(file)})
                            MenuAction("Delete",{open=false; delete(file)})
                        }
                    }
                }
            }
        }
    }
}