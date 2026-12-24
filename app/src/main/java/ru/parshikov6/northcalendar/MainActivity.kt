package ru.parshikov6.northcalendar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val Night = Color(0xFF101114)
private val Panel = Color(0xFF1B1D22)
private val PanelAlt = Color(0xFF24272E)
private val Orange = Color(0xFFFF7A24)
private val MainText = Color(0xFFF4F4F5)
private val Muted = Color(0xFF92959E)
private val ru = Locale("ru")

private data class SeasonStyle(
    val name: String, val subtitle: String, val edge: Color,
    val glow: Color, val detail: Color, val background: List<Color>
)

private fun seasonFor(date: LocalDate): SeasonStyle = when (date.monthValue) {
    12, 1, 2 -> SeasonStyle("ЗИМА", "Иней и северный свет", Color(0xFF7895A8), Color(0xFF7895A8), Color(0xFFB7CBD7),
        listOf(Color(0xFF172631), Color(0xFF1B1D22), Color(0xFF101114)))
    3, 4, 5 -> SeasonStyle("ВЕСНА", "Пробуждение природы", Color(0xFF728D70), Color(0xFF728D70), Color(0xFFA8BE91),
        listOf(Color(0xFF202C25), Color(0xFF1B1D22), Color(0xFF101114)))
    6, 7, 8 -> SeasonStyle("ЛЕТО", "Долгий северный день", Color(0xFFB18A50), Color(0xFFB18A50), Color(0xFFE0B66C),
        listOf(Color(0xFF302719), Color(0xFF1B1D22), Color(0xFF101114)))
    else -> SeasonStyle("ОСЕНЬ", "Медный свет и листья", Color(0xFFA36C4D), Color(0xFFA36C4D), Color(0xFFC28A61),
        listOf(Color(0xFF30221C), Color(0xFF1B1D22), Color(0xFF101114)))
}

internal data class CalendarTask(
    val id: Long, val title: String, val date: LocalDate,
    val time: String = "", val done: Boolean = false, val recurrence: String = "NONE",
    val description: String = "", val projectId: Long? = null, val parentTaskId: Long? = null,
    val priority: Int = 0, val inInbox: Boolean = false
)

/** Marks a task complete and creates its next dated occurrence when it is recurring. */
internal fun toggleCalendarTask(tasks: List<CalendarTask>, taskId: Long): List<CalendarTask> {
    val target = tasks.firstOrNull { it.id == taskId } ?: return tasks
    if (target.done) return tasks.map { if (it.id == taskId) it.copy(done = false) else it }
    val completed = tasks.map { if (it.id == taskId) it.copy(done = true) else it }
    fun advance(date: LocalDate): LocalDate? = when (target.recurrence) {
        "DAILY" -> date.plusDays(1)
        "WEEKLY" -> date.plusWeeks(1)
        "MONTHLY" -> date.plusMonths(1)
        "YEARLY" -> date.plusYears(1)
        else -> null
    }
    var nextDate = advance(target.date) ?: return completed
    val today = LocalDate.now()
    while (!nextDate.isAfter(today)) nextDate = advance(nextDate) ?: return completed
    val alreadyExists = tasks.any {
        it.id != target.id && !it.done && it.title == target.title &&
            it.date == nextDate && it.projectId == target.projectId &&
            it.parentTaskId == target.parentTaskId
    }
    if (alreadyExists) return completed
    val nextId = maxOf(System.currentTimeMillis(), (tasks.maxOfOrNull { it.id } ?: 0L) + 1L)
    return completed + target.copy(id = nextId, date = nextDate, done = false)
}

private class LocalTaskStore(context: android.content.Context) {
    private val prefs = context.getSharedPreferences("north_calendar_local", android.content.Context.MODE_PRIVATE)
    fun load(): List<CalendarTask> {
        val array = runCatching { JSONArray(prefs.getString("tasks", "[]")) }.getOrNull() ?: JSONArray()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val date = runCatching { LocalDate.parse(item.optString("date")) }.getOrNull() ?: continue
                add(CalendarTask(item.optLong("id", i.toLong()), item.optString("title"), date, item.optString("time"), item.optBoolean("done"), item.optString("recurrence", "NONE"), item.optString("description", ""), item.optLong("projectId", -1L).takeIf { it >= 0L }, item.optLong("parentTaskId", -1L).takeIf { it >= 0L }, item.optInt("priority", 0), item.optBoolean("inInbox", false)))
            }
        }
    }
    fun save(tasks: List<CalendarTask>) {
        val array = JSONArray()
        tasks.forEach { task ->
            array.put(JSONObject().put("id", task.id).put("title", task.title)
                .put("date", task.date.toString()).put("time", task.time).put("done", task.done).put("recurrence", task.recurrence)
                .put("description", task.description).put("projectId", task.projectId ?: -1L)
                .put("parentTaskId", task.parentTaskId ?: -1L).put("priority", task.priority).put("inInbox", task.inInbox))
        }
        prefs.edit().putString("tasks", array.toString()).apply()
    }
}

class MainActivity : ComponentActivity() {
    private var recognizer: SpeechRecognizer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { NorthCalendarScreen(this) } }
    }

    private val speechHandler = Handler(Looper.getMainLooper())
    private var speechSession = 0

    fun startOfflineSpeech(onText: (String) -> Unit, onFailure: (String) -> Unit, onListening: () -> Unit = {}, onRetry: (Int) -> Unit = {}) {
        speechSession++
        val session = speechSession
        speechHandler.removeCallbacksAndMessages(null)
        startOfflineSpeechAttempt(session, 0, onText, onFailure, onListening, onRetry)
    }

    private fun startOfflineSpeechAttempt(
        session: Int,
        attempt: Int,
        onText: (String) -> Unit,
        onFailure: (String) -> Unit,
        onListening: () -> Unit,
        onRetry: (Int) -> Unit
    ) {
        if (session != speechSession) return
        if (Build.VERSION.SDK_INT < 31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            onFailure("На телефоне не найден локальный распознаватель речи. Проверь системную службу голосового ввода и офлайн-пакет русского языка. Интернет не используется.")
            return
        }
        runCatching {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this).also { speech ->
                speech.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { if (session == speechSession) onListening() }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        if (session != speechSession) return
                        val retryable = error == SpeechRecognizer.ERROR_NETWORK ||
                            error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                            error == SpeechRecognizer.ERROR_SERVER ||
                            error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED ||
                            error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                        if (retryable && attempt < 2) {
                            recognizer?.destroy()
                            recognizer = null
                            onRetry(attempt + 1)
                            speechHandler.postDelayed({
                                if (session == speechSession) {
                                    startOfflineSpeechAttempt(session, attempt + 1, onText, onFailure, onListening, onRetry)
                                }
                            }, 700L)
                            return
                        }
                        val message = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Ошибка записи звука. Проверь микрофон и разрешение для North Calendar."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Нет разрешения на микрофон. Разреши его в настройках приложения."
                            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Локальный распознаватель не поддерживает русский язык."
                            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Не установлен офлайн-пакет русского языка. Скачай русский язык для офлайн-распознавания в настройках голосового ввода телефона."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
                                "Локальный распознаватель не отвечает даже после повторных попыток. Проверь офлайн-пакет русского языка и системную службу голосового ввода."
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Не расслышал команду после нескольких попыток. Нажми микрофон и говори сразу после сигнала."
                            else -> "Ошибка распознавания речи (код $error). Проверь офлайн-распознаватель в настройках телефона."
                        }
                        recognizer?.destroy()
                        recognizer = null
                        onFailure(message)
                    }
                    override fun onResults(results: Bundle?) {
                        if (session != speechSession) return
                        val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        recognizer?.destroy()
                        recognizer = null
                        if (phrase.isNullOrBlank()) onFailure("Не удалось разобрать фразу.") else onText(phrase)
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
                speech.startListening(intent)
            }
        }.onFailure {
            recognizer?.destroy()
            recognizer = null
            if (session == speechSession) onFailure("Не удалось запустить локальный распознаватель: ${it.localizedMessage ?: "неизвестная ошибка"}")
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }
}

private data class ParsedVoiceCommand(
    val title: String, val date: LocalDate, val time: String,
    val isMove: Boolean, val targetTitle: String?, val isInbox: Boolean = false,
    val isComplete: Boolean = false
)

private fun parseVoiceCommand(raw: String, tasks: List<CalendarTask>, base: LocalDate): ParsedVoiceCommand? {
    val text = raw.lowercase(ru).replace(",", " ").replace(Regex("\\s+"), " ").trim()
    val move = Regex("^(перенеси|перенести|сдвинь|передвинь)\\s+").containsMatchIn(text)
    val complete = Regex("^(заверши|завершить|выполни|отметь|закрой)\\s+").containsMatchIn(text)
    val inbox = !move && !complete && ("во входящие" in text || "во входящие задачи" in text)
    val timeMatch = Regex("(?:в\\s*)?(\\d{1,2})[:.](\\d{2})").find(text)
    val time = timeMatch?.let {
        val h = it.groupValues[1].toIntOrNull() ?: return@let ""
        val m = it.groupValues[2].toIntOrNull() ?: return@let ""
        if (h in 0..23 && m in 0..59) "%02d:%02d".format(h, m) else ""
    } ?: ""
    var date = when {
        "послезавтра" in text -> base.plusDays(2)
        "завтра" in text -> base.plusDays(1)
        "сегодня" in text -> base
        else -> null
    }
    val weekdays = mapOf(
        "понедельник" to DayOfWeek.MONDAY, "вторник" to DayOfWeek.TUESDAY,
        "среду" to DayOfWeek.WEDNESDAY, "среда" to DayOfWeek.WEDNESDAY,
        "четверг" to DayOfWeek.THURSDAY, "пятницу" to DayOfWeek.FRIDAY,
        "пятница" to DayOfWeek.FRIDAY, "субботу" to DayOfWeek.SATURDAY,
        "суббота" to DayOfWeek.SATURDAY, "воскресенье" to DayOfWeek.SUNDAY
    )
    weekdays.entries.firstOrNull { it.key in text }?.value?.let { day ->
        var candidate = base
        while (candidate.dayOfWeek != day || !candidate.isAfter(base)) candidate = candidate.plusDays(1)
        date = candidate
    }
    val clean = text.replace(Regex("(в\\s*)?\\d{1,2}[:.]\\d{2}"), " ")
        .replace(Regex("\\b(сегодня|завтра|послезавтра|понедельник|вторник|среду|среда|четверг|пятницу|пятница|субботу|суббота|воскресенье)\\b"), " ")
        .replace(Regex("\\b(на|в|к|по|пожалуйста|мне|напомни|создай|добавь|запиши|сохрани|запланируй|перенеси|перенести|сдвинь|передвинь|заверши|завершить|выполни|отметь|закрой|задачу|задача|во|входящие)\\b"), " ")
        .replace(Regex("\\s+"), " ").trim()
    if (move && date == null) return null
    if (move || complete) {
        val candidates = tasks.filter { task ->
            val taskTitle = task.title.lowercase(ru)
            (if (complete) !task.done else true) &&
                clean.isNotBlank() && (taskTitle.contains(clean) || clean.contains(taskTitle) ||
                    (clean.length >= 6 && taskTitle.startsWith(clean.take(6))))
        }
        if (candidates.size != 1) return null
        val target = candidates.single()
        return if (complete) ParsedVoiceCommand(target.title, target.date, target.time, false, target.title, isComplete = true)
        else ParsedVoiceCommand(target.title, date!!, time.ifBlank { target.time }, true, target.title)
    }
    val title = clean.replaceFirstChar { it.titlecase(ru) }
    if (title.isBlank()) return null
    return ParsedVoiceCommand(title, date ?: base, time, false, null, isInbox = inbox || date == null)
}

private fun voiceAgendaResponse(raw: String, tasks: List<CalendarTask>, base: LocalDate): String? {
    val phrase = raw.lowercase(ru)
    val asksToday = listOf("что у меня сегодня", "что сегодня", "план на сегодня", "мои задачи на сегодня").any { it in phrase }
    if (!asksToday) return null
    val overdue = tasks.filter { !it.done && !it.inInbox && it.date.isBefore(base) }.sortedBy { it.date }
    val today = tasks.filter { !it.done && !it.inInbox && it.date == base }
        .sortedWith(compareBy<CalendarTask> { it.time.isBlank() }.thenBy { it.time })
    val parts = buildList {
        if (overdue.isNotEmpty()) add("Просрочено: " + overdue.joinToString("; ") { it.title })
        if (today.isNotEmpty()) add("Сегодня: " + today.joinToString("; ") {
            if (it.time.isBlank()) it.title else "${it.time} — ${it.title}"
        })
    }
    return if (parts.isEmpty()) "На сегодня задач нет. День свободен." else parts.joinToString("  ")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NorthCalendarScreen(activity: MainActivity) {
    val context = LocalContext.current
    val store = remember { LocalTaskStore(context) }
    val today = remember { LocalDate.now() }
    var displayedMonth by remember { mutableIntStateOf(today.year * 12 + today.monthValue - 1) }
    val month = YearMonth.of(displayedMonth / 12, displayedMonth % 12 + 1)
    val season = seasonFor(month.atDay(1))
    val monthName = month.month.getDisplayName(TextStyle.FULL_STANDALONE, ru).replaceFirstChar { it.titlecase(ru) }
    var selectedDate by remember { mutableStateOf(today) }
    var showAddDialog by remember { mutableStateOf(false) }
    var movingCalendarTask by remember { mutableStateOf<CalendarTask?>(null) }
    var selectedSection by remember { mutableStateOf("TODAY") }
    var newTaskTitle by remember { mutableStateOf("") }
    var newTaskTime by remember { mutableStateOf("") }
    var newTaskRecurrence by remember { mutableStateOf("NONE") }
    var recurrenceMenu by remember { mutableStateOf(false) }
    var tasks by remember { mutableStateOf(store.load()) }
    var voiceMessage by remember { mutableStateOf("Голосовые команды обрабатываются локально на телефоне.") }
    var pendingVoice by remember { mutableStateOf<ParsedVoiceCommand?>(null) }
    var showVoiceConfirm by remember { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { } 
    LaunchedEffect(Unit) {
        TaskReminders.refresh(context, tasks)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun updateTasks(updated: List<CalendarTask>) { tasks = updated; store.save(updated); TaskReminders.refresh(context, updated) }
    fun changeMonth(delta: Int) {
        val next = YearMonth.of(displayedMonth / 12, displayedMonth % 12 + 1).plusMonths(delta.toLong())
        displayedMonth = next.year * 12 + next.monthValue - 1
        selectedDate = next.atDay(selectedDate.dayOfMonth.coerceAtMost(next.lengthOfMonth()))
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) activity.startOfflineSpeech(
            onText = { phrase ->
                val agenda = voiceAgendaResponse(phrase, tasks, LocalDate.now())
                if (agenda != null) voiceMessage = agenda else {
                    val parsed = parseVoiceCommand(phrase, tasks, LocalDate.now())
                    if (parsed == null) voiceMessage = "Не понял команду или найдено несколько подходящих задач. Уточни название. Например: «Перенеси тренировку на завтра на 20:00»."
                    else { pendingVoice = parsed; showVoiceConfirm = true; voiceMessage = "Распознано: $phrase" }
                }
            },
            onFailure = { voiceMessage = it },
            onListening = { voiceMessage = "Слушаю… говори команду." },
            onRetry = { attempt -> voiceMessage = "Распознавание прервалось. Повторяю попытку $attempt из 2…" }
        ) else voiceMessage = "Для голосового ввода нужно разрешение на микрофон."
    }

    Surface(Modifier.fillMaxSize(), color = Night) {
        if (selectedSection != "CALENDAR") {
            PlannerHomeScreen(
                section = selectedSection,
                onSectionChange = { selectedSection = it },
                tasks = tasks,
                onTasksChange = { updateTasks(it) },
                openQuickAdd = activity.intent?.getBooleanExtra("widget_add_task", false) == true,
                onVoice = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        activity.startOfflineSpeech(
                            onText = { phrase ->
                                val agenda = voiceAgendaResponse(phrase, tasks, LocalDate.now())
                                if (agenda != null) voiceMessage = agenda else {
                                    val parsed = parseVoiceCommand(phrase, tasks, LocalDate.now())
                                    if (parsed == null) voiceMessage = "Не понял команду или найдено несколько подходящих задач. Уточни название. Пример: «Завтра в 15:30 забрать посылку»."
                                    else { pendingVoice = parsed; showVoiceConfirm = true; voiceMessage = "Распознано: $phrase" }
                                }
                            },
                            onFailure = { voiceMessage = it },
                            onListening = { voiceMessage = "Слушаю… говори команду." },
                            onRetry = { attempt -> voiceMessage = "Распознавание прервалось. Повторяю попытку $attempt из 2…" }
                        )
                    } else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            )
        } else Box {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(17.dp)
            ) {
                Spacer(Modifier.height(26.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("NORTH", color = Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text("Календарь", color = MainText, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text("Твой порядок — без лишнего шума", color = Muted, fontSize = 13.sp)
                    }
                    SeasonMark(season)
                }
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                        .background(Brush.verticalGradient(season.background))
                        .border(1.dp, season.edge.copy(alpha = 0.85f), RoundedCornerShape(24.dp))
                        .pointerInput(displayedMonth) {
                            var dragTotal = 0f
                            var changed = false
                            detectHorizontalDragGestures(
                                onDragEnd = { dragTotal = 0f; changed = false },
                                onDragCancel = { dragTotal = 0f; changed = false }
                            ) { _, amount ->
                                if (!changed) {
                                    dragTotal += amount
                                    if (dragTotal <= -70f) { changeMonth(1); changed = true }
                                    else if (dragTotal >= 70f) { changeMonth(-1); changed = true }
                                }
                            }
                        }
                        .padding(18.dp)
                ) {
                    SeasonAtmosphere(season)
                    Spacer(Modifier.height(15.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            AnimatedContent(targetState = monthName to month.year,
                                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "month-title") { value ->
                                Text("${value.first} ${value.second}", color = MainText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            }
                            
                        }
                        Row {
                            MonthArrow(Icons.Default.ChevronLeft) { changeMonth(-1) }
                            Spacer(Modifier.width(6.dp))
                            MonthArrow(Icons.Default.ChevronRight) { changeMonth(1) }
                        }
                    }
                    Spacer(Modifier.height(17.dp))
                    Row(Modifier.fillMaxWidth()) { listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
                        Text(it, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp)
                    } }
                    Spacer(Modifier.height(9.dp))
                    val firstOffset = month.atDay(1).dayOfWeek.value - 1
                    val days = month.lengthOfMonth()
                    val cells = ((firstOffset + days + 6) / 7) * 7
                    for (week in 0 until cells / 7) Row(Modifier.fillMaxWidth()) {
                        for (dayIndex in 0..6) {
                            val day = week * 7 + dayIndex - firstOffset + 1
                            Box(Modifier.weight(1f).height(43.dp), contentAlignment = Alignment.Center) {
                                if (day in 1..days) {
                                    val date = month.atDay(day)
                                    val dayBackground by animateColorAsState(
                                        when { date == today -> Orange; date == selectedDate -> season.edge.copy(alpha = 0.32f); else -> Color.Transparent },
                                        tween(180), label = "day-highlight")
                                    Box(Modifier.size(35.dp).clip(CircleShape).background(dayBackground).clickable { selectedDate = date },
                                        contentAlignment = Alignment.Center) {
                                        Text(day.toString(), color = if (date == today) Night else MainText,
                                            fontWeight = if (date == today || date == selectedDate) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp)
                                    }
                                    if (tasks.any { it.date == date }) Box(Modifier.padding(top = 30.dp).size(3.dp).clip(CircleShape).background(season.detail))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))

                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Задачи", color = MainText, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                            Text(selectedDate.format(DateTimeFormatter.ofPattern("d MMMM", ru)), color = Muted, fontSize = 12.sp)
                        }
                        Text("${tasks.count { it.date == selectedDate && it.done }}/${tasks.count { it.date == selectedDate }}", color = season.detail, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(13.dp))
                    val dayTasks = tasks.filter { it.date == selectedDate }.sortedBy { it.time }
                    if (dayTasks.isEmpty()) Text("На этот день задач пока нет.", color = Muted, fontSize = 13.sp)
                    else dayTasks.forEach { task ->
                        TaskRow(task = task, accent = season.detail,
                            onToggle = { updateTasks(toggleCalendarTask(tasks, task.id)) },
                            onMove = { movingCalendarTask = task })
                    }
                }
                Text(voiceMessage, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 155.dp))
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 102.dp).padding(top = 12.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                FloatingActionButton(onClick = { showAddDialog = true }, containerColor = PanelAlt, contentColor = MainText) {
                    Icon(Icons.Default.Add, contentDescription = "Добавить задачу")
                }
                Spacer(Modifier.width(18.dp))
                FloatingActionButton(onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        activity.startOfflineSpeech(
                            onText = { phrase ->
                                val agenda = voiceAgendaResponse(phrase, tasks, LocalDate.now())
                                if (agenda != null) voiceMessage = agenda else {
                                    val parsed = parseVoiceCommand(phrase, tasks, LocalDate.now())
                                    if (parsed == null) voiceMessage = "Не понял команду или найдено несколько подходящих задач. Уточни название. Пример: «Завтра в 15:30 забрать посылку»."
                                    else { pendingVoice = parsed; showVoiceConfirm = true; voiceMessage = "Распознано: $phrase" }
                                }
                            }, onFailure = { voiceMessage = it }, onListening = { voiceMessage = "Слушаю… говори команду." },
                            onRetry = { attempt -> voiceMessage = "Распознавание прервалось. Повторяю попытку $attempt из 2…" })
                    } else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }, containerColor = Orange, contentColor = Night) {
                    Icon(Icons.Default.Mic, contentDescription = "Голосовая команда")
                }
            }
            PlannerBottomNavigation(
                section = selectedSection,
                onSectionChange = { selectedSection = it },
                tasks = tasks,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    if (movingCalendarTask != null) {
        val taskToMove = movingCalendarTask!!
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = taskToMove.date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { movingCalendarTask = null },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { millis ->
                        val newDate = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                        updateTasks(tasks.map { if (it.id == taskToMove.id) it.copy(date = newDate, inInbox = false) else it })
                        selectedDate = newDate
                        displayedMonth = newDate.year * 12 + newDate.monthValue - 1
                    }
                    movingCalendarTask = null
                }) { Text("Перенести", color = Orange) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        val newDate = today.plusDays(1)
                        updateTasks(tasks.map { if (it.id == taskToMove.id) it.copy(date = newDate, inInbox = false) else it })
                        selectedDate = newDate
                        displayedMonth = newDate.year * 12 + newDate.monthValue - 1
                        movingCalendarTask = null
                    }) { Text("На завтра", color = Orange) }
                    TextButton(onClick = { movingCalendarTask = null }) { Text("Отмена", color = Muted) }
                }
            }
        ) { DatePicker(state = dateState) }
    }

    if (showAddDialog) AlertDialog(
        onDismissRequest = { showAddDialog = false }, containerColor = Panel,
        title = { Text("Новая задача", color = MainText) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = newTaskTitle, onValueChange = { newTaskTitle = it }, singleLine = true,
                label = { Text("Что нужно сделать?") }, colors = fieldColors())
            OutlinedTextField(value = newTaskTime, onValueChange = { newTaskTime = it }, singleLine = true,
                label = { Text("Время, например 18:30") }, colors = fieldColors())
            Box {
                OutlinedButton(onClick = { recurrenceMenu = true }) { Text("Повтор: " + when (newTaskRecurrence) { "DAILY" -> "Ежедневно"; "WEEKLY" -> "Еженедельно"; "MONTHLY" -> "Ежемесячно"; "YEARLY" -> "Ежегодно"; else -> "Не повторять" }, color = Orange) }
                DropdownMenu(expanded = recurrenceMenu, onDismissRequest = { recurrenceMenu = false }) {
                    listOf("NONE" to "Не повторять", "DAILY" to "Ежедневно", "WEEKLY" to "Еженедельно", "MONTHLY" to "Ежемесячно", "YEARLY" to "Ежегодно").forEach { (key, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { newTaskRecurrence = key; recurrenceMenu = false })
                    }
                }
            }
        } },
        confirmButton = { TextButton(onClick = {
            val title = newTaskTitle.trim()
            if (title.isNotEmpty()) {
                updateTasks(tasks + CalendarTask(System.currentTimeMillis(), title, selectedDate, newTaskTime.trim(), recurrence = newTaskRecurrence))
                newTaskTitle = ""; newTaskTime = ""; newTaskRecurrence = "NONE"; showAddDialog = false
            }
        }) { Text("Добавить", color = Orange) } },
        dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Отмена", color = Muted) } }
    )

    if (showVoiceConfirm && pendingVoice != null) {
        val command = pendingVoice!!
        AlertDialog(onDismissRequest = { showVoiceConfirm = false; pendingVoice = null }, containerColor = Panel,
            title = { Text(when { command.isMove -> "Перенести задачу?"; command.isComplete -> "Завершить задачу?"; else -> "Создать задачу?" }, color = MainText) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(command.title, color = MainText, fontWeight = FontWeight.SemiBold)
                if (!command.isComplete) Text(if (command.isInbox) "Во входящие · без даты" else "${command.date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", ru))} · ${command.time.ifBlank { "без времени" }}", color = season.detail)
                Text(when { command.isComplete -> "Задача будет отмечена выполненной."; command.isMove -> "Существующая задача будет перенесена, напоминание автоматически обновится."; command.isInbox -> "Сохраню задачу во входящие. Дату можно назначить позже."; else -> "Задача сохранится на телефоне. Напоминание будет локальным." }, color = Muted, fontSize = 12.sp)
            } },
            confirmButton = { TextButton(onClick = {
                if (command.isMove || command.isComplete) {
                    val target = tasks.firstOrNull { it.title == command.targetTitle && (!command.isComplete || !it.done) }
                    if (target != null) {
                        if (command.isComplete) {
                            updateTasks(toggleCalendarTask(tasks, target.id))
                        } else {
                            updateTasks(tasks.map { if (it.id == target.id) it.copy(date = command.date, time = command.time) else it })
                        }
                    }
                } else {
                    updateTasks(tasks + CalendarTask(System.currentTimeMillis(), command.title, command.date, command.time, inInbox = command.isInbox))
                }
                if (!command.isInbox && !command.isComplete) {
                    selectedDate = command.date
                    displayedMonth = command.date.year * 12 + command.date.monthValue - 1
                }
                showVoiceConfirm = false; pendingVoice = null
                voiceMessage = "Изменения сохранены на этом устройстве."
            }) { Text("Подтвердить", color = Orange) } },
            dismissButton = { TextButton(onClick = { showVoiceConfirm = false; pendingVoice = null }) { Text("Отмена", color = Muted) } }
        )
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MainText, unfocusedTextColor = MainText, focusedBorderColor = Orange,
    unfocusedBorderColor = Muted, focusedLabelColor = Orange, unfocusedLabelColor = Muted, cursorColor = Orange
)

@Composable
private fun SeasonAtmosphere(season: SeasonStyle) {
    val motifs = when (season.name) {
        "ЗИМА" -> listOf("❄", "✧", "❅", "⛰", "✦")
        "ВЕСНА" -> listOf("❀", "✿", "❧", "✧", "❀")
        "ЛЕТО" -> listOf("☼", "✧", "△", "☀", "✦")
        else -> listOf("🍂", "✦", "🍁", "❧", "🍂")
    }
    Row(Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(16.dp))
        .background(Brush.horizontalGradient(listOf(season.edge.copy(alpha = 0.42f), season.glow.copy(alpha = 0.18f), PanelAlt.copy(alpha = 0.72f))))
        .border(1.dp, season.edge.copy(alpha = 0.42f), RoundedCornerShape(16.dp)).padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            motifs.forEachIndexed { index, symbol ->
                Text(symbol, color = season.detail.copy(alpha = if (index % 2 == 0) 0.95f else 0.58f), fontSize = if (index == 0) 24.sp else 16.sp)
            }
        }
    }
}

@Composable
private fun SeasonMark(season: SeasonStyle) {
    Column(horizontalAlignment = Alignment.End) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(season.glow.copy(alpha = 0.16f))
            .border(1.dp, season.edge.copy(alpha = 0.7f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Text(when (season.name) { "ЗИМА" -> "❄"; "ВЕСНА" -> "✿"; "ЛЕТО" -> "☼"; else -> "🍂" }, color = season.detail, fontSize = 20.sp)
        }
    }
}

@Composable
private fun TaskRow(task: CalendarTask, accent: Color, onToggle: () -> Unit, onMove: () -> Unit) {
    val sweep by animateFloatAsState(if (task.done) 1f else 0f, tween(620), label = "task-burn")
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(12.dp))
        .background(PanelAlt).clickable(onClick = onToggle).padding(horizontal = 11.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth().height(29.dp).align(Alignment.CenterStart)
                .graphicsLayer { scaleX = sweep; transformOrigin = TransformOrigin(0f, 0.5f); alpha = 0.48f }
                .clip(RoundedCornerShape(7.dp)).background(Brush.horizontalGradient(listOf(Color(0xFFFFC46B), Color(0xFFFF7628), Color(0xFF8F351B)))))
            Column(Modifier.align(Alignment.CenterStart)) {
                Text(task.title, color = if (task.done) Muted else MainText, fontSize = 14.sp,
                    textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None)
                if (task.time.isNotBlank()) Text(task.time, color = accent, fontSize = 11.sp)
            }
        }
        IconButton(onClick = onMove, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.CalendarMonth, contentDescription = "Перенести на другую дату", tint = accent, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(4.dp))
        Box(Modifier.size(25.dp).clip(CircleShape).background(if (task.done) accent else Color.Transparent)
            .border(1.dp, if (task.done) accent else Muted, CircleShape), contentAlignment = Alignment.Center) {
            if (task.done) Icon(Icons.Default.Check, contentDescription = "Выполнено", tint = Night, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun MonthArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(PanelAlt).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = MainText)
    }
}
