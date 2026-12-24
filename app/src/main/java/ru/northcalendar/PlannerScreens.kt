package ru.parshikov6.northcalendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PlannerBg = Color(0xFF101114)
private val PlannerPanel = Color(0xFF1B1D22)
private val PlannerCard = Color(0xFF24272E)
private val PlannerOrange = Color(0xFFFF7A24)
private val PlannerText = Color(0xFFF4F4F5)
private val PlannerMuted = Color(0xFF92959E)
private val plannerRu = Locale("ru")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlannerHomeScreen(
    section: String,
    onSectionChange: (String) -> Unit,
    tasks: List<CalendarTask>,
    onTasksChange: (List<CalendarTask>) -> Unit,
    openQuickAdd: Boolean = false,
    onVoice: () -> Unit
) {
    val today = LocalDate.now()
    val context = LocalContext.current
    val projectStore = remember { LocalProjectStore(context) }
    var projects by remember { mutableStateOf(projectStore.load()) }
    var inboxDraft by remember { mutableStateOf("") }
    var projectDraft by remember { mutableStateOf("") }
    var showProjectDialog by remember { mutableStateOf(false) }
    var selectedProject by remember { mutableStateOf<Long?>(null) }
    var showTaskDialog by remember { mutableStateOf(openQuickAdd) }
    var taskDraft by remember { mutableStateOf("") }
    var taskTimeDraft by remember { mutableStateOf("") }
    var taskProjectId by remember { mutableStateOf<Long?>(null) }
    var taskParentId by remember { mutableStateOf<Long?>(null) }
    var editingTaskId by remember { mutableStateOf<Long?>(null) }
    var taskDateDraft by remember { mutableStateOf(today.toString()) }
    var taskDescriptionDraft by remember { mutableStateOf("") }
    var taskPriorityDraft by remember { mutableIntStateOf(0) }
    var taskRecurrenceDraft by remember { mutableStateOf("NONE") }
    var taskValidationError by remember { mutableStateOf<String?>(null) }
    var taskTimeMenuExpanded by remember { mutableStateOf(false) }
    var recurrenceMenuExpanded by remember { mutableStateOf(false) }
    var movingTask by remember { mutableStateOf<CalendarTask?>(null) }
    var weekSelectedDate by remember { mutableStateOf(today) }
    var bulkSelectMode by remember { mutableStateOf(false) }
    var selectedBulkTaskIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var bulkMovingIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkMovePicker by remember { mutableStateOf(false) }
    var confirmMoveAll by remember { mutableStateOf(false) }
    var weekDayBounds by remember { mutableStateOf<Map<LocalDate, Rect>>(emptyMap()) }
    var draggedTaskId by remember { mutableStateOf<Long?>(null) }
    var hoveredDropDate by remember { mutableStateOf<LocalDate?>(null) }

    fun editTask(task: CalendarTask) {
        editingTaskId = task.id
        taskDraft = task.title
        taskTimeDraft = task.time
        taskDateDraft = task.date.toString()
        taskDescriptionDraft = task.description
        taskPriorityDraft = task.priority
        taskRecurrenceDraft = task.recurrence
        taskProjectId = task.projectId
        taskParentId = task.parentTaskId
        showTaskDialog = true
    }

    Column(Modifier.fillMaxSize().background(PlannerBg)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("NORTH", color = PlannerOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text(
                        when (section) { "INBOX" -> "Входящие"; "PROJECTS" -> "Проекты"; else -> "Мой день" },
                        color = PlannerText, fontSize = 29.sp, fontWeight = FontWeight.Bold
                    )
                    Text(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", plannerRu)).replaceFirstChar { it.titlecase(plannerRu) },
                        color = PlannerMuted, fontSize = 13.sp)
                }
                IconButton(onClick = onVoice) {
                    Icon(Icons.Default.Mic, contentDescription = "Голосовой помощник", tint = PlannerOrange)
                }
            }

            when (section) {
                "INBOX" -> {
                    Text("Быстрый захват", color = PlannerText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = inboxDraft, onValueChange = { inboxDraft = it },
                            modifier = Modifier.weight(1f), singleLine = true,
                            placeholder = { Text("Записать задачу…") },
                            colors = plannerFieldColors()
                        )
                        FilledIconButton(
                            onClick = {
                                val title = inboxDraft.trim()
                                if (title.isNotEmpty()) {
                                    onTasksChange(tasks + CalendarTask(System.currentTimeMillis(), title, today, inInbox = true))
                                    inboxDraft = ""
                                }
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = PlannerOrange, contentColor = PlannerBg)
                        ) { Text("+", fontSize = 23.sp) }
                    }
                    val incoming = tasks.filter { it.inInbox && !it.done }.sortedByDescending { it.id }
                    Text("Неразобранные · ${incoming.size}", color = PlannerMuted, fontSize = 13.sp)
                    if (incoming.isEmpty()) EmptyPlannerState("Пока пусто", "Добавляй сюда мысли и дела, а дату назначишь позже.")
                    incoming.forEach { task ->
                        PlannerTaskCard(task, onEdit = { editTask(task) }, onMove = { movingTask = task }, trailing = {
                            TextButton(onClick = {
                                onTasksChange(tasks.map { if (it.id == task.id) it.copy(date = today, inInbox = false) else it })
                            }) { Text("На сегодня", color = PlannerOrange) }
                        }, onToggle = {
                            onTasksChange(toggleCalendarTask(tasks, task.id))
                        })
                    }
                    tasks.filter { it.inInbox && it.done }.forEach { task ->
                        PlannerTaskCard(task, onEdit = { editTask(task) }, onMove = { movingTask = task }, onToggle = {
                            onTasksChange(toggleCalendarTask(tasks, task.id))
                        })
                    }
                }
                "PROJECTS" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Твои направления", color = PlannerText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { showProjectDialog = true }) { Text("+ Проект", color = PlannerOrange) }
                    }
                    if (projects.isEmpty()) EmptyPlannerState("Проектов пока нет", "Создай проект, чтобы объединять связанные задачи.")
                    projects.filter { !it.archived }.forEach { project ->
                        val projectTasks = tasks.filter { it.projectId == project.id }
                        val completed = projectTasks.count { it.done }
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(PlannerPanel).clickable {
                            selectedProject = if (selectedProject == project.id) null else project.id
                        }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Folder, contentDescription = null, tint = PlannerOrange)
                                Spacer(Modifier.width(10.dp))
                                Text(project.name, color = PlannerText, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text("$completed/${projectTasks.size}", color = PlannerMuted, fontSize = 12.sp)
                            }
                            if (project.description.isNotBlank()) Text(project.description, color = PlannerMuted, fontSize = 12.sp)
                            LinearProgressIndicator(
                                progress = { if (projectTasks.isEmpty()) 0f else completed.toFloat() / projectTasks.size },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                color = PlannerOrange, trackColor = PlannerCard
                            )
                            if (selectedProject == project.id) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Задачи проекта", color = PlannerMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                    TextButton(onClick = {
                                        taskProjectId = project.id
                                        taskParentId = null
                                        taskDraft = ""
                                        taskTimeDraft = ""
                                        showTaskDialog = true
                                    }) { Text("+ Задача", color = PlannerOrange) }
                                }
                                val rootTasks = projectTasks.filter { it.parentTaskId == null }
                                if (rootTasks.isEmpty()) Text("Добавь первую задачу проекта.", color = PlannerMuted, fontSize = 12.sp)
                                rootTasks.forEach { task ->
                                    PlannerTaskCard(task, onEdit = { editTask(task) }, onMove = { movingTask = task }, trailing = {
                                        TextButton(onClick = {
                                            taskProjectId = project.id
                                            taskParentId = task.id
                                            taskDraft = ""
                                            taskTimeDraft = ""
                                            showTaskDialog = true
                                        }) { Text("+ Подзадача", color = PlannerOrange, fontSize = 11.sp) }
                                    }, onToggle = {
                                        onTasksChange(toggleCalendarTask(tasks, task.id))
                                    })
                                    projectTasks.filter { it.parentTaskId == task.id }.forEach { child ->
                                        Row(Modifier.padding(start = 18.dp)) {
                                            PlannerTaskCard(child, subtitle = "Подзадача", onEdit = { editTask(child) }, onMove = { movingTask = child }, onToggle = {
                                                onTasksChange(toggleCalendarTask(tasks, child.id))
                                            })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    val overdue = tasks.filter { !it.done && !it.inInbox && it.date.isBefore(today) }.sortedBy { it.date }
                    val todayTasks = tasks.filter { !it.inInbox && it.date == today }.sortedWith(compareBy<CalendarTask> { it.time.isBlank() }.thenBy { it.time })
                    val doneCount = todayTasks.count { it.done }
                    val totalCount = todayTasks.size
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PlannerPanel).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Прогресс дня", color = PlannerText, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text("$doneCount из $totalCount", color = PlannerOrange, fontWeight = FontWeight.SemiBold)
                        }
                        LinearProgressIndicator(
                            progress = { if (totalCount == 0) 0f else doneCount.toFloat() / totalCount },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                            color = PlannerOrange, trackColor = PlannerCard
                        )
                    }
                    if (overdue.isNotEmpty()) {
                        Text("Просрочено · ${overdue.size}", color = Color(0xFFFF9A72), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        overdue.forEach { task ->
                            PlannerTaskCard(task, subtitle = task.date.format(DateTimeFormatter.ofPattern("d MMM", plannerRu)), onEdit = { editTask(task) }, onMove = { movingTask = task }, onToggle = {
                                onTasksChange(toggleCalendarTask(tasks, task.id))
                            })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Сегодня", color = PlannerText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            taskProjectId = null
                            taskParentId = null
                            taskDraft = ""
                            taskTimeDraft = ""
                            showTaskDialog = true
                        }) { Text("+ Задача", color = PlannerOrange) }
                    }
                    if (todayTasks.isEmpty()) EmptyPlannerState("День свободен", "Добавь задачу или запиши идею во входящие.")
                    todayTasks.forEach { task ->
                        PlannerTaskCard(task, onEdit = { editTask(task) }, onMove = { movingTask = task }, onToggle = {
                            onTasksChange(toggleCalendarTask(tasks, task.id))
                        })
                    }
                    Spacer(Modifier.height(4.dp))
                    val weekStart = weekSelectedDate.with(DayOfWeek.MONDAY)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("План на неделю", color = PlannerText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = { confirmMoveAll = true },
                            enabled = tasks.any { !it.done && !it.inInbox },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
                            Text("Все задачи → день", color = PlannerOrange, fontSize = 10.sp)
                        }
                        TextButton(onClick = { weekSelectedDate = weekSelectedDate.minusWeeks(1) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("‹", color = PlannerOrange, fontSize = 23.sp)
                        }
                        TextButton(onClick = { weekSelectedDate = today },
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 2.dp)) {
                            Text("Сегодня", color = PlannerMuted, fontSize = 11.sp)
                        }
                        TextButton(onClick = { weekSelectedDate = weekSelectedDate.plusWeeks(1) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("›", color = PlannerOrange, fontSize = 23.sp)
                        }
                    }
                    val weekDates = (0..6).map { weekStart.plusDays(it.toLong()) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        weekDates.forEach { date ->
                            val count = tasks.count { !it.inInbox && it.date == date && !it.done }
                            val selected = weekSelectedDate == date
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .background(when { hoveredDropDate == date -> PlannerOrange.copy(alpha = 0.34f); selected -> PlannerOrange.copy(alpha = 0.18f); else -> PlannerPanel })
                                    .border(if (hoveredDropDate == date) 2.dp else 1.dp, if (hoveredDropDate == date || selected) PlannerOrange else PlannerCard, RoundedCornerShape(12.dp))
                                    .onGloballyPositioned { coordinates -> weekDayBounds = weekDayBounds + (date to coordinates.boundsInRoot()) }
                                    .clickable { weekSelectedDate = date }.padding(vertical = 9.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, plannerRu).replaceFirstChar { it.titlecase(plannerRu) }.take(2),
                                    color = if (selected) PlannerOrange else PlannerMuted, fontSize = 10.sp)
                                Text(date.dayOfMonth.toString(), color = PlannerText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Box(Modifier.size(5.dp).clip(CircleShape).background(if (count > 0) PlannerOrange else Color.Transparent))
                            }
                        }
                    }
                    val selectedDayTasks = tasks.filter { !it.inInbox && it.date == weekSelectedDate }
                        .sortedWith(compareBy<CalendarTask> { it.time.isBlank() }.thenBy { it.time })
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PlannerPanel).padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(weekSelectedDate.format(DateTimeFormatter.ofPattern("EEEE", plannerRu)).replaceFirstChar { it.titlecase(plannerRu) },
                                    color = PlannerOrange, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(weekSelectedDate.format(DateTimeFormatter.ofPattern("d MMMM", plannerRu)),
                                    color = PlannerMuted, fontSize = 11.sp)
                            }
                            TextButton(onClick = {
                                bulkSelectMode = !bulkSelectMode
                                selectedBulkTaskIds = emptySet()
                            }) { Text(if (bulkSelectMode) "Отмена" else "Выбрать", color = PlannerOrange, fontSize = 11.sp) }
                            TextButton(onClick = {
                                taskProjectId = null
                                taskParentId = null
                                taskDraft = ""
                                taskTimeDraft = ""
                                taskDateDraft = weekSelectedDate.toString()
                                showTaskDialog = true
                            }) { Text("+ Задача", color = PlannerOrange) }
                        }
                        Text("Зажми задачу и перетащи на нужный день недели", color = PlannerMuted, fontSize = 10.sp)
                        if (selectedDayTasks.isEmpty()) {
                            Text("На этот день задач нет.", color = PlannerMuted, fontSize = 12.sp)
                        } else {
                            selectedDayTasks.forEach { task ->
                                if (bulkSelectMode) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = task.id in selectedBulkTaskIds,
                                            onCheckedChange = { checked ->
                                                selectedBulkTaskIds = if (checked) selectedBulkTaskIds + task.id else selectedBulkTaskIds - task.id
                                            },
                                            colors = CheckboxDefaults.colors(checkedColor = PlannerOrange, uncheckedColor = PlannerMuted)
                                        )
                                        Box(Modifier.weight(1f)) {
                                            PlannerTaskCard(task, onEdit = { editTask(task) }, onMove = { movingTask = task }, onToggle = {
                                                onTasksChange(toggleCalendarTask(tasks, task.id))
                                            })
                                        }
                                    }
                                } else {
                                    PlannerTaskCard(task, onEdit = { editTask(task) }, onMove = { movingTask = task },
                                        onDragStart = { draggedTaskId = task.id; hoveredDropDate = null },
                                        onDragMove = { position -> hoveredDropDate = weekDayBounds.entries.firstOrNull { it.value.contains(position) }?.key },
                                        onDragDrop = { id, position ->
                                            val targetDate = weekDayBounds.entries.firstOrNull { it.value.contains(position) }?.key
                                            if (targetDate != null) {
                                                onTasksChange(tasks.map { if (it.id == id) it.copy(date = targetDate, inInbox = false) else it })
                                                weekSelectedDate = targetDate
                                            }
                                            draggedTaskId = null
                                            hoveredDropDate = null
                                        }, onToggle = {
                                        onTasksChange(toggleCalendarTask(tasks, task.id))
                                    })
                                }
                            }
                            if (bulkSelectMode) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        selectedBulkTaskIds = if (selectedBulkTaskIds.size == selectedDayTasks.size) emptySet()
                                            else selectedDayTasks.map { it.id }.toSet()
                                    }) { Text("Выбрать все", color = PlannerMuted, fontSize = 11.sp) }
                                    Text("${selectedBulkTaskIds.size} выбрано", color = PlannerMuted, fontSize = 11.sp,
                                        modifier = Modifier.weight(1f))
                                    TextButton(
                                        enabled = selectedBulkTaskIds.isNotEmpty(),
                                        onClick = {
                                            bulkMovingIds = selectedBulkTaskIds
                                            showBulkMovePicker = true
                                        }
                                    ) { Text("Перенести", color = PlannerOrange) }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        PlannerBottomNavigation(section, onSectionChange, tasks)
    }

    if (confirmMoveAll) {
        AlertDialog(
            onDismissRequest = { confirmMoveAll = false },
            containerColor = PlannerPanel,
            title = { Text("Перенести все невыполненные?", color = PlannerText) },
            text = { Text("Все задачи с датой, кроме входящих и уже выполненных, будут перенесены на выбранный день.", color = PlannerMuted) },
            confirmButton = {
                TextButton(onClick = {
                    bulkMovingIds = tasks.filter { !it.done && !it.inInbox }.map { it.id }.toSet()
                    confirmMoveAll = false
                    showBulkMovePicker = bulkMovingIds.isNotEmpty()
                }) { Text("Продолжить", color = PlannerOrange) }
            },
            dismissButton = { TextButton(onClick = { confirmMoveAll = false }) { Text("Отмена", color = PlannerMuted) } }
        )
    }

    if ( (section == "TODAY" || section == "HOME") && tasks.any { !it.done && !it.inInbox }) {
        // Reserved for a future compact bulk-planning shortcut.
    }

    if (showBulkMovePicker) {
        val bulkDateState = rememberDatePickerState(
            initialSelectedDateMillis = weekSelectedDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showBulkMovePicker = false; bulkMovingIds = emptySet() },
            confirmButton = {
                TextButton(onClick = {
                    bulkDateState.selectedDateMillis?.let { millis ->
                        val newDate = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                        onTasksChange(tasks.map { if (it.id in bulkMovingIds) it.copy(date = newDate, inInbox = false) else it })
                        weekSelectedDate = newDate
                    }
                    showBulkMovePicker = false
                    bulkMovingIds = emptySet()
                    selectedBulkTaskIds = emptySet()
                    bulkSelectMode = false
                }) { Text("Перенести", color = PlannerOrange) }
            },
            dismissButton = { TextButton(onClick = { showBulkMovePicker = false; bulkMovingIds = emptySet() }) { Text("Отмена", color = PlannerMuted) } }
        ) { DatePicker(state = bulkDateState) }
    }

    if (movingTask != null) {
        val taskToMove = movingTask!!
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = taskToMove.date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { movingTask = null },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { millis ->
                        val newDate = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                        onTasksChange(tasks.map { if (it.id == taskToMove.id) it.copy(date = newDate, inInbox = false) else it })
                    }
                    movingTask = null
                }) { Text("Перенести", color = PlannerOrange) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onTasksChange(tasks.map { if (it.id == taskToMove.id) it.copy(date = today.plusDays(1), inInbox = false) else it })
                        movingTask = null
                    }) { Text("На завтра", color = PlannerOrange) }
                    TextButton(onClick = { movingTask = null }) { Text("Отмена", color = PlannerMuted) }
                }
            }
        ) { DatePicker(state = dateState) }
    }

    if (showTaskDialog) {
        AlertDialog(
            onDismissRequest = { showTaskDialog = false },
            containerColor = PlannerPanel,
            title = { Text(when { editingTaskId != null -> "Изменить задачу"; taskParentId != null -> "Новая подзадача"; taskProjectId != null -> "Новая задача проекта"; else -> "Новая задача" }, color = PlannerText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = taskDraft,
                        onValueChange = { taskDraft = it; taskValidationError = null },
                        singleLine = true,
                        label = { Text("Название задачи *") },
                        placeholder = { Text("Например, купить продукты") },
                        colors = plannerFieldColors(),
                        isError = taskValidationError?.contains("название", ignoreCase = true) == true
                    )
                    OutlinedTextField(
                        value = taskDescriptionDraft,
                        onValueChange = { taskDescriptionDraft = it },
                        minLines = 2,
                        label = { Text("Описание (необязательно)") },
                        placeholder = { Text("Подробности задачи") },
                        colors = plannerFieldColors()
                    )
                    OutlinedTextField(
                        value = taskDateDraft,
                        onValueChange = { taskDateDraft = it },
                        singleLine = true,
                        placeholder = { Text("Дата: ГГГГ-ММ-ДД") },
                        colors = plannerFieldColors()
                    )
                    Box {
                        OutlinedButton(
                            onClick = { taskTimeMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PlannerText),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (taskValidationError?.contains("время", ignoreCase = true) == true) Color(0xFFFF9A72) else PlannerMuted),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp)
                        ) {
                            Text(
                                if (taskTimeDraft.isBlank()) "Время · не задано" else "Время · $taskTimeDraft",
                                modifier = Modifier.weight(1f),
                                color = if (taskTimeDraft.isBlank()) PlannerMuted else PlannerText
                            )
                            Text("▾", color = PlannerOrange)
                        }
                        DropdownMenu(
                            expanded = taskTimeMenuExpanded,
                            onDismissRequest = { taskTimeMenuExpanded = false },
                            modifier = Modifier.heightIn(max = 320.dp).background(PlannerPanel)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Без времени", color = PlannerText) },
                                onClick = {
                                    taskTimeDraft = ""
                                    taskValidationError = null
                                    taskTimeMenuExpanded = false
                                }
                            )
                            (0..47).forEach { slot ->
                                val option = "%02d:%02d".format(slot / 2, (slot % 2) * 30)
                                DropdownMenuItem(
                                    text = { Text(option, color = PlannerText) },
                                    onClick = {
                                        taskTimeDraft = option
                                        taskValidationError = null
                                        taskTimeMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    taskValidationError?.let { error ->
                        Text(error, color = Color(0xFFFF9A72), fontSize = 12.sp)
                    }
                    TextButton(onClick = { taskPriorityDraft = (taskPriorityDraft + 1) % 3 }) {
                        Text("Приоритет: " + listOf("Обычный", "Важный", "Срочный")[taskPriorityDraft] + " · изменить", color = PlannerOrange)
                    }
                    Box {
                        OutlinedButton(onClick = { recurrenceMenuExpanded = true }) {
                            Text("Повтор: " + when (taskRecurrenceDraft) {
                                "DAILY" -> "Ежедневно"; "WEEKLY" -> "Еженедельно"
                                "MONTHLY" -> "Ежемесячно"; "YEARLY" -> "Ежегодно"
                                else -> "Не повторять"
                            }, color = PlannerOrange)
                        }
                        DropdownMenu(expanded = recurrenceMenuExpanded, onDismissRequest = { recurrenceMenuExpanded = false }) {
                            listOf(
                                "NONE" to "Не повторять", "DAILY" to "Ежедневно",
                                "WEEKLY" to "Еженедельно", "MONTHLY" to "Ежемесячно",
                                "YEARLY" to "Ежегодно"
                            ).forEach { (key, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = {
                                    taskRecurrenceDraft = key
                                    recurrenceMenuExpanded = false
                                })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val title = taskDraft.trim()
                    val rawTime = taskTimeDraft.trim()
                    val time = rawTime.replace('.', ':')
                    val date = runCatching { LocalDate.parse(taskDateDraft.trim()) }.getOrNull()
                    val validTime = time.isBlank() || runCatching {
                        val parts = time.split(":")
                        parts.size == 2 && parts[0].toInt() in 0..23 && parts[1].toInt() in 0..59
                    }.getOrDefault(false)
                    taskValidationError = when {
                        title.isBlank() -> "Укажи название задачи в первом поле."
                        date == null -> "Проверь дату. Нужен формат ГГГГ-ММ-ДД."
                        !validTime -> "Проверь время. Например, 13:50 или 13.50."
                        else -> null
                    }
                    if (taskValidationError == null && date != null) {
                        val editedId = editingTaskId
                        onTasksChange(
                            if (editedId != null) tasks.map { task ->
                                if (task.id == editedId) task.copy(
                                    title = title, date = date, time = time,
                                    description = taskDescriptionDraft.trim(),
                                    priority = taskPriorityDraft,
                                    recurrence = taskRecurrenceDraft
                                ) else task
                            } else tasks + CalendarTask(
                                id = System.currentTimeMillis(),
                                title = title,
                                date = date,
                                time = time,
                                description = taskDescriptionDraft.trim(),
                                projectId = taskProjectId,
                                parentTaskId = taskParentId,
                                priority = taskPriorityDraft,
                                recurrence = taskRecurrenceDraft
                            )
                        )
                        taskDraft = ""
                        taskTimeDraft = ""
                        taskDateDraft = today.toString()
                        taskDescriptionDraft = ""
                        taskPriorityDraft = 0
                        taskRecurrenceDraft = "NONE"
                        taskValidationError = null
                        editingTaskId = null
                        showTaskDialog = false
                    }
                }) { Text(if (editingTaskId != null) "Сохранить" else "Добавить", color = PlannerOrange) }
            },
            dismissButton = { TextButton(onClick = { showTaskDialog = false; editingTaskId = null }) { Text("Отмена", color = PlannerMuted) } }
        )
    }

    if (showProjectDialog) {
        AlertDialog(
            onDismissRequest = { showProjectDialog = false },
            containerColor = PlannerPanel,
            title = { Text("Новый проект", color = PlannerText) },
            text = {
                OutlinedTextField(value = projectDraft, onValueChange = { projectDraft = it },
                    singleLine = true, placeholder = { Text("Например, ремонт") }, colors = plannerFieldColors())
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = projectDraft.trim()
                    if (name.isNotEmpty()) {
                        projects = projects + PlannerProject(System.currentTimeMillis(), name)
                        projectStore.save(projects)
                        projectDraft = ""
                        showProjectDialog = false
                    }
                }) { Text("Создать", color = PlannerOrange) }
            },
            dismissButton = { TextButton(onClick = { showProjectDialog = false }) { Text("Отмена", color = PlannerMuted) } }
        )
    }
}

@Composable
internal fun PlannerBottomNavigation(
    section: String,
    onSectionChange: (String) -> Unit,
    tasks: List<CalendarTask>,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth().background(PlannerPanel).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlannerNavItem("TODAY", "Мой день", Icons.Default.Check, section, onSectionChange)
        PlannerNavItem("INBOX", "Входящие", Icons.Default.Inbox, section, onSectionChange,
            badge = tasks.count { it.inInbox && !it.done })
        PlannerNavItem("PROJECTS", "Проекты", Icons.Default.Folder, section, onSectionChange)
        PlannerNavItem("CALENDAR", "Календарь", Icons.Default.CalendarMonth, section, onSectionChange)
    }
}

@Composable
private fun PlannerNavItem(
    key: String, label: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: String, onSelect: (String) -> Unit, badge: Int = 0
) {
    Column(Modifier.clickable { onSelect(key) }.padding(horizontal = 5.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        BadgedBox(badge = { if (badge > 0) Badge(containerColor = PlannerOrange, contentColor = PlannerBg) { Text(badge.toString()) } }) {
            Icon(icon, contentDescription = label, tint = if (selected == key) PlannerOrange else PlannerMuted)
        }
        Text(label, color = if (selected == key) PlannerOrange else PlannerMuted, fontSize = 10.sp)
    }
}

@Composable
private fun PlannerTaskCard(
    task: CalendarTask,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onMove: (() -> Unit)? = null,
    onDragStart: (() -> Unit)? = null,
    onDragMove: ((Offset) -> Unit)? = null,
    onDragDrop: ((Long, Offset) -> Unit)? = null,
    onToggle: () -> Unit
) {
    var taskCoordinates by remember(task.id) { mutableStateOf<LayoutCoordinates?>(null) }
    var lastDragPosition by remember(task.id) { mutableStateOf(Offset.Unspecified) }
    val dragModifier = if (onDragDrop != null && onDragStart != null) Modifier
        .onGloballyPositioned { taskCoordinates = it }
        .pointerInput(task.id) {
            detectDragGesturesAfterLongPress(
                onDragStart = { onDragStart() },
                onDrag = { change, _ ->
                    change.consume()
                    lastDragPosition = taskCoordinates?.localToRoot(change.position) ?: Offset.Unspecified
                    onDragMove?.invoke(lastDragPosition)
                },
                onDragEnd = { onDragDrop(task.id, lastDragPosition) },
                onDragCancel = { onDragDrop(task.id, Offset.Unspecified) }
            )
        } else Modifier
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PlannerCard)
        .clickable(onClick = onToggle).then(dragModifier).padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(task.title, color = if (task.done) PlannerMuted else PlannerText, fontSize = 14.sp,
                textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None)
            val detail = listOfNotNull(
                task.time.takeIf { it.isNotBlank() },
                subtitle,
                when (task.priority) { 2 -> "Срочно"; 1 -> "Важно"; else -> null }
            ).joinToString(" · ")
            if (detail.isNotBlank()) Text(detail, color = if (task.priority == 2) Color(0xFFFF9A72) else PlannerMuted, fontSize = 11.sp)
            if (task.description.isNotBlank()) Text(task.description, color = PlannerMuted, fontSize = 11.sp, maxLines = 2)
        }
        trailing?.invoke()
        if (onMove != null) {
            TextButton(onClick = onMove, modifier = Modifier.height(32.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = PlannerOrange, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(2.dp))
                Text("Дата", color = PlannerOrange, fontSize = 10.sp)
            }
        }
        if (onEdit != null) {
            IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "Изменить задачу", tint = PlannerMuted, modifier = Modifier.size(15.dp))
            }
        }
        Box(Modifier.size(23.dp).clip(CircleShape).background(if (task.done) PlannerOrange else Color.Transparent),
            contentAlignment = Alignment.Center) {
            if (task.done) Icon(Icons.Default.Check, contentDescription = "Выполнено", tint = PlannerBg, modifier = Modifier.size(16.dp))
            else Box(Modifier.fillMaxSize().padding(1.dp).clip(CircleShape).background(Color.Transparent))
        }
    }
}

@Composable
private fun EmptyPlannerState(title: String, description: String) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PlannerPanel).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = PlannerText, fontWeight = FontWeight.SemiBold)
        Text(description, color = PlannerMuted, fontSize = 12.sp)
    }
}

@Composable
private fun plannerFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = PlannerText, unfocusedTextColor = PlannerText,
    focusedBorderColor = PlannerOrange, unfocusedBorderColor = PlannerMuted,
    focusedLabelColor = PlannerOrange, unfocusedLabelColor = PlannerMuted,
    cursorColor = PlannerOrange
)
