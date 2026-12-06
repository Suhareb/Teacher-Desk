@file:OptIn(ExperimentalMaterial3Api::class)

package android.suhareb.teacher.desk.ui.screens

import android.suhareb.teacher.desk.data.Student
import android.suhareb.teacher.desk.data.markKey
import android.suhareb.teacher.desk.logic.attendanceFor
import android.suhareb.teacher.desk.logic.fmt1
import android.suhareb.teacher.desk.logic.fmtNum
import android.suhareb.teacher.desk.logic.hasScore
import android.suhareb.teacher.desk.ui.AppCard
import android.suhareb.teacher.desk.ui.AppViewModel
import android.suhareb.teacher.desk.ui.ChartPoint
import android.suhareb.teacher.desk.ui.Dropdown
import android.suhareb.teacher.desk.ui.EmptyNote
import android.suhareb.teacher.desk.ui.Opt
import android.suhareb.teacher.desk.ui.PerformanceChart
import android.suhareb.teacher.desk.ui.toOpts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun StudentDetailScreen(vm: AppViewModel, student: Student, dark: Boolean) {
    val d = vm.data
    val att = d.attendanceFor(student.id)
    var subjectFilter by rememberSaveable { mutableStateOf("All") }
    var selected by remember(subjectFilter) { mutableStateOf<Int?>(null) }

    val rows = d.assessments.filter { subjectFilter == "All" || it.subject == subjectFilter }.mapNotNull { a ->
        val m = d.marks[markKey(a.id, student.id)]
        if (m != null && m.max > 0 && m.hasScore()) Triple(a, m, m.score!! / m.max * 100) else null
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) { Text(student.name.take(1), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                Column {
                    Text(student.name, style = MaterialTheme.typography.titleLarge)
                    Text("${student.school} | Class: ${student.cls}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        AppCard {
            Text("Attendance Overview", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column {
                    Text("Attendance Rate", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${att.percent}%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Column {
                    Text("Days Recorded: ${att.total}")
                    Text("Present Days: ${att.present}")
                }
            }
            LinearProgressIndicator(progress = { att.percent / 100f }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Present (${att.present})", style = MaterialTheme.typography.labelSmall)
                Text("Total Tracked (${att.total})", style = MaterialTheme.typography.labelSmall)
            }
        }
        AppCard {
            Text("Performance Curve", style = MaterialTheme.typography.titleMedium)
            Dropdown(
                "Subject", subjectFilter,
                listOf(Opt("All", "All Subjects")) + d.teacher.subjects.toOpts(),
                { subjectFilter = it }, Modifier.fillMaxWidth(),
            )
            if (rows.isEmpty()) {
                EmptyNote("No scored assessments recorded for this filter.")
            } else {
                PerformanceChart(rows.map { (a, _, pct) -> ChartPoint(a.topic, pct, "") }, selected, { selected = it }, dark = dark)
                selected?.let { i ->
                    rows.getOrNull(i)?.let { (a, m, pct) ->
                        Text(
                            "${i + 1}. ${a.topic} (${a.subject}): ${fmtNum(m.score!!)} / ${fmtNum(m.max)} — ${fmt1(pct)}%",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
                Text("Tap a point for details. Numbers under the points follow the order below.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                rows.forEachIndexed { i, (a, m, pct) ->
                    Text("${i + 1}. ${a.topic} — ${fmtNum(m.score!!)}/${fmtNum(m.max)} (${fmt1(pct)}%)", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
