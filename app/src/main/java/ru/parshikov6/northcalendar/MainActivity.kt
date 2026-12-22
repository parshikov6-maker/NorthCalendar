package ru.parshikov6.northcalendar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    val monthName = month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale("ru"))
        .replaceFirstChar { it.titlecase(Locale("ru")) }

    Surface(Modifier.fillMaxSize(), color = Night) {
        Box {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Spacer(Modifier.height(28.dp))
                Text("NORTH", color = Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text("Календарь", color = MainText, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("Твой порядок — без лишнего шума", color = Muted, fontSize = 14.sp)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Panel).padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("$monthName ${month.year}", color = MainText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Row {
                            MonthArrow(Icons.Default.ChevronLeft) { displayedMonth-- }
                            Spacer(Modifier.width(6.dp))
                            MonthArrow(Icons.Default.ChevronRight) { displayedMonth++ }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth()) {
                        listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
                            Text(it, color = Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val firstOffset = month.atDay(1).dayOfWeek.value - 1
                    val days = month.lengthOfMonth()
                    val cells = ((firstOffset + days + 6) / 7) * 7
                    for (week in 0 until cells / 7) {
                        Row(Modifier.fillMaxWidth()) {
                            for (dayIndex in 0..6) {
                                val day = week * 7 + dayIndex - firstOffset + 1
                                Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                                    if (day in 1..days) {
                                        val isToday = month.atDay(day) == today
                                        Box(Modifier.size(36.dp).clip(CircleShape).background(if (isToday) Orange else Color.Transparent), contentAlignment = Alignment.Center) {
                                            Text(day.toString(), color = if (isToday) Night else MainText, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Panel).padding(18.dp)) {
                    Text("Ближайшее", color = MainText, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(4.dp, 42.dp).clip(CircleShape).background(Orange))
                        Column(Modifier.padding(start = 12.dp)) {
                            Text("Пока событий нет", color = MainText, fontWeight = FontWeight.Medium)
                            Text("Добавь первую встречу или задачу", color = Muted, fontSize = 13.sp)
                        }
                    }
                }
                Text("Стартовая версия. События, напоминания и виджеты подключим следующими этапами.", color = Muted, fontSize = 12.sp)
            }
            FloatingActionButton(
                onClick = { },
                modifier = Modifier.align(Alignment.BottomEnd).padding(22.dp),
                containerColor = Orange,
                contentColor = Night
            ) { Icon(Icons.Default.Add, contentDescription = "Добавить событие") }
        }
    }
}

@Composable
private fun MonthArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(PanelAlt).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = MainText)
    }
}
