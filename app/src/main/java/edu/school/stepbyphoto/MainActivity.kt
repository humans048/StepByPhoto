package edu.school.stepbyphoto

import android.graphics.BitmapFactory
import android.content.ActivityNotFoundException
import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.DateFormat
import java.io.File
import java.util.Date

private val Cream = Color(0xFFF6F3EB)
private val Ink = Color(0xFF123E46)
private val Green = Color(0xFF225D4C)
private val Mint = Color(0xFFDFEDE2)
private val Muted = Color(0xFF4C6562)
private val HelpColor = Color(0xFF9A4229)
private val Rounded = RoundedCornerShape(20.dp)

class MainActivity : ComponentActivity() {
    private val model: PracticeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Green, onPrimary = Color.White, surface = Cream, onSurface = Ink,
                background = Cream, onBackground = Ink, secondaryContainer = Mint, onSecondaryContainer = Ink,
            )) { PracticeApp(model) }
        }
    }
}

@Composable
private fun PracticeApp(model: PracticeViewModel) {
    val context = LocalContext.current
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var soundMessage by remember { mutableStateOf("") }
    var exitPractice by rememberSaveable { mutableStateOf(false) }
    var cameraConsent by remember { mutableStateOf(false) }
    var assist by remember { mutableStateOf(false) }
    var cameraFront by remember { mutableStateOf(true) }
    var cameraMessage by remember { mutableStateOf("") }
    var signal by remember { mutableStateOf(HandSignal.Starting) }
    var reminder by remember { mutableStateOf<HandSignal?>(null) }
    var confirmStep by remember { mutableStateOf(false) }
    val cameraAccess = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed && model.screen == Screen.Practice) {
            signal = HandSignal.Starting
            assist = true
        } else if (!allowed) cameraMessage = "相機權限未開啟，可以繼續看圖練習。"
    }
    fun stopAudio() {
        player?.release()
        player = null
    }
    val currentStep = model.step
    val compact = LocalConfiguration.current.screenHeightDp < 690
    LaunchedEffect(model.screen, model.position, currentStep) {
        stopAudio()
        soundMessage = ""
        reminder = null
        confirmStep = false
        signal = HandSignal.Starting
        if (model.screen != Screen.Practice) assist = false
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                assist = false
                reminder = null
                confirmStep = false
                stopAudio()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) { onDispose { stopAudio() } }

    fun replay(step: Step) {
        stopAudio()
        val original = starterTasks.flatMap { it.steps }.firstOrNull { it.demo == step.demo }
        val mediaId = context.resources.getIdentifier(step.demo, "raw", context.packageName)
        val next = try {
            when {
                step.audio.isNotEmpty() -> {
                    MediaPlayer().also { media ->
                        try {
                            media.setDataSource(step.audio)
                            media.prepare()
                        } catch (error: Exception) {
                            media.release()
                            throw error
                        }
                    }
                }
                original?.text == step.text && mediaId != 0 -> MediaPlayer.create(context, mediaId)
                else -> null
            }
        } catch (_: Exception) { null }
        player = next
        soundMessage = if (next == null) "這一步沒有可播放的語音，請看文字提示。" else ""
        next?.start()
    }

    fun back() {
        when (model.screen) {
            Screen.Home -> Unit
            Screen.Practice -> exitPractice = true
            Screen.Help -> model.navigate(Screen.Practice)
            Screen.Edit, Screen.History -> model.navigate(Screen.Staff)
            else -> model.navigate(Screen.Home)
        }
    }
    BackHandler(model.screen != Screen.Home) { if (!model.busy) back() }

    val header = when (model.screen) {
        Screen.Home -> "今日練習"
        Screen.Practice -> model.active?.title.orEmpty()
        Screen.Help -> "我需要幫忙"
        Screen.Summary -> "本次練習"
        Screen.Staff -> "教材管理"
        Screen.Edit -> "編輯教材"
        Screen.History -> "練習紀錄"
    }
    Column(Modifier.fillMaxSize().background(Cream).safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(painterResource(R.drawable.app_logo), null, Modifier.size(36.dp))
                Text("一步一圖", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            if (model.screen != Screen.Home) {
                TextButton(onClick = { back() }, enabled = !model.busy) {
                    Text(if (model.screen == Screen.Practice) "結束練習" else "返回", fontSize = 16.sp)
                }
            }
        }
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        key(model.screen) {
            val scroll = rememberScrollState()
            LaunchedEffect(model.error) {
                if (model.error.isNotEmpty()) scroll.animateScrollTo(0)
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                .widthIn(max = 640.dp).align(Alignment.CenterHorizontally)
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading(header)
                if (model.error.isNotEmpty()) Text(model.error, color = HelpColor, fontSize = 16.sp)
                when (model.screen) {
                    Screen.Home -> {
                        Text("選一個任務，照著照片慢慢做。", fontSize = 17.sp, color = Muted)
                        model.tasks.forEach { task -> TaskCard(task, model.busy) { model.start(task) } }
                        Action("教材管理與紀錄", { model.navigate(Screen.Staff) }, outlined = true)
                        Text("內建教材可離線練習", color = Muted, fontSize = 14.sp)
                    }
                    Screen.Practice -> if (currentStep != null) {
                        val total = model.active?.steps?.size ?: 1
                        Text("第 ${model.position + 1} 步，共 $total 步", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(progress = { (model.position + 1f) / total }, modifier = Modifier.fillMaxWidth().height(7.dp))
                        if (assist) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val previewHeight = if (compact) 124.dp else 165.dp
                                Photo(currentStep, Modifier.weight(1f).height(previewHeight))
                                key(model.position, model.active?.id, cameraFront) {
                                    LiveHandPreview(cameraFront,
                                        currentStep.demo == "wash_3" && currentStep.text == "搓洗手心、手背和指縫",
                                        Modifier.weight(1f).height(previewHeight).clip(Rounded).background(Color.Black)) { seen, prompt ->
                                        signal = seen
                                        if (prompt) reminder = seen
                                    }
                                }
                            }
                            Text("左：步驟照片　右：相機預覽", color = Muted, fontSize = 14.sp)
                        } else Photo(currentStep, Modifier.fillMaxWidth().height(if (compact) 162.dp else 225.dp))
                        Text(currentStep.text, fontSize = if (compact) 22.sp else 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Action("重播說明", { replay(currentStep) }, Modifier.weight(1f), outlined = true)
                            Action("我需要幫忙", model::requestHelp, Modifier.weight(1f), color = HelpColor)
                        }
                        if (soundMessage.isNotEmpty()) Text(soundMessage, color = Muted, fontSize = 15.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Action("上一步", model::previous, Modifier.weight(1f), outlined = true, enabled = model.position > 0 && !model.busy)
                            Action("完成這一步", {
                                if (assist && signal != HandSignal.Visible && signal != HandSignal.Rubbing) confirmStep = true
                                else model.next()
                            }, Modifier.weight(1.3f), enabled = !model.busy)
                        }
                        if (assist) {
                            Text(signal.message, fontSize = 16.sp, color = Muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Action("切換相機", {
                                    signal = HandSignal.Starting
                                    reminder = null
                                    cameraFront = !cameraFront
                                }, Modifier.weight(1f), outlined = true)
                                Action("關閉相機", { assist = false; reminder = null }, Modifier.weight(1f), outlined = true)
                            }
                        } else {
                            Action("開啟相機輔助", { cameraMessage = ""; cameraConsent = true }, outlined = true)
                            if (cameraMessage.isNotEmpty()) Text(cameraMessage, color = Muted, fontSize = 15.sp)
                        }
                    }
                    Screen.Help -> {
                        Surface(color = Mint, shape = Rounded) {
                            Text("請找身邊的\n工作人員", Modifier.fillMaxWidth().padding(32.dp),
                                fontSize = 30.sp, lineHeight = 40.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                        }
                        Text("第 ${model.position + 1} 步　${currentStep?.text.orEmpty()}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("先停在這一步，等人來協助。", fontSize = 18.sp)
                        Action("回到練習", { model.navigate(Screen.Practice) })
                    }
                    Screen.Summary -> model.result?.let { record ->
                        Surface(color = Mint, shape = Rounded) {
                            Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Heading(if (record.finished) "練習完成" else "練習已結束")
                                RecordDetails(record)
                            }
                        }
                        Text("可以和工作人員一起回顧這次練習。", fontSize = 17.sp, color = Muted)
                        Action("回到任務", { model.navigate(Screen.Home) })
                        Action("查看練習紀錄", { model.navigate(Screen.History) }, outlined = true)
                    }
                    Screen.Staff -> {
                        Action("新增教材", { model.edit() }, enabled = !model.busy)
                        Action("查看練習紀錄", { model.navigate(Screen.History) }, outlined = true)
                        model.tasks.forEach { task -> TaskCard(task, model.busy, "編輯") { model.edit(task) } }
                    }
                    Screen.Edit -> model.draft?.let { Editor(it, model) }
                    Screen.History -> {
                        Text("這些是本機的完成和求助操作紀錄。", fontSize = 17.sp, color = Muted)
                        if (model.history.isEmpty()) Text("目前還沒有紀錄。")
                        model.history.forEach { record ->
                            Surface(color = Color.White, shape = Rounded) {
                                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    RecordDetails(record)
                                    Text(DateFormat.getDateTimeInstance().format(Date(record.time)), color = Muted, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (exitPractice) {
        AlertDialog(onDismissRequest = { exitPractice = false }, title = { Text("結束這次練習？") },
            text = { Text("會保留目前完成的步驟和求助紀錄。") },
            confirmButton = { TextButton(onClick = { exitPractice = false; model.finish(false) }) { Text("結束並儲存") } },
            dismissButton = { TextButton(onClick = { exitPractice = false }) { Text("繼續練習") } })
    }
    if (cameraConsent && model.screen == Screen.Practice) {
        AlertDialog(onDismissRequest = { cameraConsent = false }, title = { Text("要開啟相機輔助嗎？") },
            text = { Text("相機會在手機上辨識手部。搓手時會觀察雙手是否靠近並來回移動。畫面不會錄下或上傳。你也可以只看圖片練習。") },
            confirmButton = { TextButton(onClick = {
                cameraConsent = false
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    signal = HandSignal.Starting
                    assist = true
                } else cameraAccess.launch(Manifest.permission.CAMERA)
            }) { Text("同意並開啟") } },
            dismissButton = { TextButton(onClick = { cameraConsent = false }) { Text("先不用") } })
    }
    val alert = reminder
    if (confirmStep && assist && currentStep != null) {
        AlertDialog(onDismissRequest = { confirmStep = false }, title = { Text("要再確認這一步嗎？") },
            text = { Text("${signal.message}。請確認你已完成「${currentStep.text}」。") },
            confirmButton = { TextButton(onClick = { confirmStep = false; reminder = null; model.next() }) { Text("已確認，繼續") } },
            dismissButton = { TextButton(onClick = { confirmStep = false; reminder = null; replay(currentStep) }) { Text("重播說明") } })
    } else if (alert != null && assist && model.screen == Screen.Practice && !exitPractice) {
        AlertDialog(onDismissRequest = { reminder = null }, title = { Text("要再看一次這一步嗎？") },
            text = { Text("${alert.message}。你可以再聽一次「${currentStep?.text.orEmpty()}」。") },
            confirmButton = { TextButton(onClick = { reminder = null; currentStep?.let { replay(it) } }) { Text("重播這一步") } },
            dismissButton = { TextButton(onClick = { reminder = null }) { Text("我繼續練習") } })
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, color = Ink)
}

@Composable
private fun Action(label: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(),
    outlined: Boolean = false, enabled: Boolean = true, color: Color = Green) {
    val shape = RoundedCornerShape(14.dp)
    val content: @Composable () -> Unit = {
        Text(label, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
    if (outlined) OutlinedButton(onClick, modifier.heightIn(min = 54.dp), enabled, shape,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) { content() }
    else Button(onClick, modifier.heightIn(min = 54.dp), enabled, shape,
        colors = ButtonDefaults.buttonColors(containerColor = color),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) { content() }
}

@Composable
private fun Photo(step: Step, modifier: Modifier) {
    val context = LocalContext.current
    val bitmap = remember(step.photo) { if (step.photo.isBlank()) null else BitmapFactory.decodeFile(step.photo)?.asImageBitmap() }
    val resource = remember(step.demo) { context.resources.getIdentifier(step.demo, "drawable", context.packageName) }
    val frame = modifier.clip(Rounded).background(Mint)
    when {
        bitmap != null -> Image(bitmap, step.text, frame, contentScale = ContentScale.Fit)
        resource != 0 -> Image(painterResource(resource), step.text, frame, contentScale = ContentScale.Fit)
        else -> Box(frame, contentAlignment = Alignment.Center) { Text("尚未加入照片", color = Muted) }
    }
}

@Composable
private fun TaskCard(task: Task, busy: Boolean, action: String = "開始", onClick: () -> Unit) {
    Card(onClick = onClick, enabled = !busy, shape = Rounded,
        colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Photo(task.steps.first(), Modifier.size(76.dp))
            Column(Modifier.weight(1f)) {
                Text(task.title, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("${task.steps.size} 個步驟", fontSize = 15.sp, color = Muted)
            }
            Text(action, color = Green, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RecordDetails(record: PracticeRow) {
    Text(record.task, fontWeight = FontWeight.Bold, fontSize = 22.sp)
    Text("${if (record.finished) "已完成" else "提早結束"}  ·  完成 ${record.completed}/${record.total} 步", fontSize = 17.sp)
    Text("求助 ${record.help} 次", fontSize = 17.sp)
    if (record.helpSteps.isNotBlank()) Text("求助步驟：${record.helpSteps}", fontSize = 16.sp)
}

@Composable
private fun Editor(task: Task, model: PracticeViewModel) {
    val context = LocalContext.current
    var target by rememberSaveable { mutableIntStateOf(0) }
    var cameraFile by rememberSaveable { mutableStateOf("") }
    var cameraError by remember { mutableStateOf("") }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success && cameraFile.isNotBlank()) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.camera", File(cameraFile))
            model.importMedia(target, uri, true)
        }
    }
    fun takePhoto() {
        cameraError = ""
        val folder = File(context.cacheDir, "camera").apply { mkdirs() }
        try {
            val file = File.createTempFile("step-", ".jpg", folder)
            cameraFile = file.absolutePath
            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.camera", file))
        } catch (_: ActivityNotFoundException) {
            cameraError = "這台裝置無法開啟相機，可以用「選照片」。"
        } catch (_: java.io.IOException) {
            cameraError = "無法暫存照片，請確認裝置空間。"
        }
    }
    val photoPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) takePhoto() else cameraError = "相機權限未開啟，可以用「選照片」。"
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        if (it != null) model.importMedia(target, it, true)
    }
    val audio = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        if (it != null) model.importMedia(target, it, false)
    }
    OutlinedTextField(task.title, model::title, Modifier.fillMaxWidth(), label = { Text("任務名稱") },
        singleLine = true, enabled = !model.busy)
    Text("每個任務可設定 3 到 6 步。文字改動後可選入對應的語音檔。", fontSize = 15.sp, color = Muted)
    if (cameraError.isNotEmpty()) Text(cameraError, color = HelpColor)
    task.steps.forEachIndexed { index, step ->
        Surface(color = Color.White, shape = Rounded) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("第 ${index + 1} 步", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(step.text, { value -> model.updateStep(index) { it.copy(text = value.take(80)) } },
                    Modifier.fillMaxWidth(), label = { Text("這一步要做什麼") }, enabled = !model.busy)
                if (step.photo.isNotBlank() || step.demo.isNotBlank()) Photo(step, Modifier.fillMaxWidth().height(106.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action("拍照", {
                        target = index
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                            takePhoto()
                        else photoPermission.launch(Manifest.permission.CAMERA)
                    }, Modifier.weight(1f), outlined = true, enabled = !model.busy)
                    Action("選照片", { target = index; photos.launch("image/*") }, Modifier.weight(1f), outlined = true, enabled = !model.busy)
                    Action(if (step.audio.isBlank()) "選語音" else "換語音", { target = index; audio.launch("audio/*") },
                        Modifier.weight(1f), outlined = true, enabled = !model.busy)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { model.move(index, -1) }, enabled = index > 0 && !model.busy) { Text("上移") }
                    TextButton(onClick = { model.move(index, 1) }, enabled = index < task.steps.lastIndex && !model.busy) { Text("下移") }
                    TextButton(onClick = { model.resize(index) }, enabled = task.steps.size > 3 && !model.busy) { Text("刪除這步") }
                }
            }
        }
    }
    Action("新增步驟", { model.resize() }, outlined = true, enabled = task.steps.size < 6 && !model.busy)
    Action("儲存教材", model::save, enabled = !model.busy)
}
