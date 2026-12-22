package ru.parshikov6.northcalendar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private val Night = Color(0xFF101114)
private val Panel = Color(0xFF1B1D22)
private val PanelAlt = Color(0xFF24272E)
private val Orange = Color(0xFFFF7A24)
private val MainText = Color(0xFFF4F4F5)
private val Muted = Color(0xFF92959E)

private data class SeasonStyle(
    val name: String,
    val subtitle: String,
    val edge: Color,
    val glow: Color,
    val detail: Color
)

private fun seasonFor(date: LocalDate): SeasonStyle = when (date.monthValue) {
    12, 1, 2 -> SeasonStyle("ЗИМА", "Иней и северный свет", Color(0xFF7895A8), Color(0xFF7895A8), Color(0xFFB7CBD7))
    3, 4, 5 -> SeasonStyle("ВЕСНА", "Первые листья", Color(0xFF728D70), Color(0xFF728D70), Color(0xFFA8BE91))
    6, 7, 8 -> SeasonStyle("ЛЕТО", "Тёплый свет", Color(0xFFB18A50), Color(0xFFB18A50), Color(0xFFE0B66C))
    else -> SeasonStyle("ОСЕНЬ", "Медные оттенки", Color(0xFFA36C4D), Color(0xFFA36C4D), Color(0xFFC28A61))
}

private data class CalendarTask(val id: Int, val title: String, val done: Boolean = false)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { NorthCalendarScreen() } }
    }
}

@Composable
private fun NorthCalendarScreen() {
    val today = remember { LocalDate.now() }
    var displayedMonth by remember { mutableIntStateOf(today.year * 12 + today.monthValue - 1) }
    val month = YearMonth.of(displayedMonth / 12, displayedMonth % 12 + 1)
    val season = seasonFor(month.atDay(1))
    val monthName = month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale("ru"))
        .replaceFirstChar { it.titlecase(Locale("ru")) }
    var selectedDate by remember { mutableStateOf(today) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newTaskTitle by remember { mutableStateOf("") }
    var nextTaskId by remember { mutableIntStateOf(3) }
    var tasks by remember {
        mutableStateOf(
            listOf(
                CalendarTask(1, "Разобрать планы на неделю"),
                CalendarTask(2, "Не забыть важные дела")
            )
        )
    }

    Surface(Modifier.fillMaxSize(), color = Night) {
        Box {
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
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.verticalGradient(listOf(season.glow.copy(alpha = 0.18f), Panel, Panel)))
                        .border(1.dp, season.edge.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
                        .padding(18.dp)
                ) {
                    SeasonAtmosphere(season)
                    Spacer(Modifier.height(15.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            AnimatedContent(
                                targetState = monthName to month.year,
                                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                                label = "month-title"
                            ) { value ->
                                Text("${value.first} ${value.second}", color = MainText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(season.name.lowercase().replaceFirstChar { it.titlecase(Locale("ru")) }, color = season.detail, fontSize = 11.sp, letterSpacing = 1.2.sp)
                        }
                        Row {
                            MonthArrow(Icons.Default.ChevronLeft) {
                                displayedMonth--
                                selectedDate = YearMonth.of(displayedMonth / 12, displayedMonth % 12 + 1).atDay(1)
                            }
                            Spacer(Modifier.width(6.dp))
                            MonthArrow(Icons.Default.ChevronRight) {
                                displayedMonth++
                                selectedDate = YearMonth.of(displayedMonth / 12, displayedMonth % 12 + 1).atDay(1)
                            }
                        }
                    }
                    Spacer(Modifier.height(17.dp))
                    Row(Modifier.fillMaxWidth()) {
                        listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
                            Text(it, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                    val firstOffset = month.atDay(1).dayOfWeek.value - 1
                    val days = month.lengthOfMonth()
                    val cells = ((firstOffset + days + 6) / 7) * 7
                    for (week in 0 until cells / 7) {
                        Row(Modifier.fillMaxWidth()) {
                            for (dayIndex in 0..6) {
                                val day = week * 7 + dayIndex - firstOffset + 1
                                Box(Modifier.weight(1f).height(43.dp), contentAlignment = Alignment.Center) {
                                    if (day in 1..days) {
                                        val date = month.atDay(day)
                                        val isToday = date == today
                                        val isSelected = date == selectedDate
                                        val dayBackground by animateColorAsState(
                                            targetValue = when {
                                                isToday -> Orange
                                                isSelected -> season.edge.copy(alpha = 0.28f)
                                                else -> Color.Transparent
                                            },
                                            animationSpec = tween(180),
                                            label = "day-highlight"
                                        )
                                        Box(
                                            Modifier.size(35.dp).clip(CircleShape).background(dayBackground)
                                                .clickable { selectedDate = date },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                day.toString(),
                                                color = if (isToday) Night else MainText,
                                                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                                fontSize = 14.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(1.dp).background(season.edge.copy(alpha = 0.22f)))
                        Text("  ${season.subtitle}  ", color = Muted, fontSize = 10.sp)
                        Box(Modifier.weight(1f).height(1.dp).background(season.edge.copy(alpha = 0.22f)))
                    }
                }

                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Задачи", color = MainText, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", Locale("ru"))),
                                color = Muted,
                                fontSize = 12.sp
                            )
                        }
                        Text("${tasks.count { it.done }}/${tasks.size}", color = season.detail, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(13.dp))
                    if (tasks.isEmpty()) {
                        Text("Пока задач нет. Добавь первое дело.", color = Muted, fontSize = 13.sp)
                    } else {
                        tasks.forEach { task ->
                            TaskRow(task = task, accent = season.detail) {
                                tasks = tasks.map { if (it.id == task.id) it.copy(done = !it.done) else it }
                            }
                        }
                    }
                }
                Text(
                    "Сезонное оформление меняется автоматически. Даты и задачи остаются в центре внимания.",
                    color = Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 94.dp)
                )
            }

            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(22.dp),
                containerColor = Orange,
                contentColor = Night
            ) { Icon(Icons.Default.Add, contentDescription = "Добавить задачу") }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = Panel,
            title = { Text("Новая задача", color = MainText) },
            text = {
                OutlinedTextField(
                    value = newTaskTitle,
                    onValueChange = { newTaskTitle = it },
                    singleLine = true,
                    label = { Text("Что нужно сделать?") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MainText,
                        unfocusedTextColor = MainText,
                        focusedBorderColor = Orange,
                        unfocusedBorderColor = Muted,
                        focusedLabelColor = Orange,
                        unfocusedLabelColor = Muted,
                        cursorColor = Orange
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val title = newTaskTitle.trim()
                    if (title.isNotEmpty()) {
                        tasks = tasks + CalendarTask(nextTaskId++, title)
                        newTaskTitle = ""
                        showAddDialog = false
                    }
                }) { Text("Добавить", color = Orange) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Отмена", color = Muted) }
            }
        )
    }
}

@Composable
private fun SeasonAtmosphere(season: SeasonStyle) {
    val symbols = when (season.name) {
        "ЗИМА" -> listOf("❄", "✧", "❅", "⛰")
        "ВЕСНА" -> listOf("✿", "❀", "❧", "✧")
        "ЛЕТО" -> listOf("☼", "✧", "△", "☀")
        else -> listOf("🍂", "✦", "🍁", "❧")
    }
    Row(
        Modifier.fillMaxWidth()
            .height(62.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(season.edge.copy(alpha = 0.28f), season.glow.copy(alpha = 0.10f), PanelAlt.copy(alpha = 0.72f))))
            .border(1.dp, season.edge.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("СЕЗОН NORTH", color = season.detail, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
            Text(season.subtitle, color = MainText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            symbols.forEachIndexed { index, symbol ->
                Text(symbol, color = season.detail.copy(alpha = if (index == 0) 0.95f else 0.55f), fontSize = if (index == 0) 23.sp else 16.sp)
            }
        }
    }
}

@Composable
private fun SeasonMark(season: SeasonStyle) {
    Column(horizontalAlignment = Alignment.End) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                .background(season.glow.copy(alpha = 0.10f))
                .border(1.dp, season.edge.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                when (season.name) { "ЗИМА" -> "❄"; "ВЕСНА" -> "✿"; "ЛЕТО" -> "☼"; else -> "✦" },
                color = season.detail,
                fontSize = 20.sp
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(season.name, color = season.detail, fontSize = 9.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TaskRow(task: CalendarTask, accent: Color, onToggle: () -> Unit) {
    val sweep by animateFloatAsState(
        targetValue = if (task.done) 1f else 0f,
        animationSpec = tween(durationMillis = 620),
        label = "task-burn"
    )
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(12.dp))
            .background(PanelAlt).clickable(onClick = onToggle).padding(horizontal = 11.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            Box(
                Modifier.fillMaxWidth().height(29.dp).align(Alignment.CenterStart)
                    .graphicsLayer {
                        scaleX = sweep
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        alpha = 0.48f
                    }
                    .clip(RoundedCornerShape(7.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFC46B), Color(0xFFFF7628), Color(0xFF8F351B))))
            )
            Text(
                task.title,
                color = if (task.done) Muted else MainText,
                fontSize = 14.sp,
                textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                modifier = Modifier.align(Alignment.CenterStart).padding(vertical = 4.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(25.dp).clip(CircleShape)
                .background(if (task.done) accent else Color.Transparent)
                .border(1.dp, if (task.done) accent else Muted, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (task.done) Icon(Icons.Default.Check, contentDescription = "Выполнено", tint = Night, modifier = Modifier.size(17.dp))
        }
    }
}


@Composable
private fun MonthArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).background(PanelAlt).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = MainText)
    }
}
