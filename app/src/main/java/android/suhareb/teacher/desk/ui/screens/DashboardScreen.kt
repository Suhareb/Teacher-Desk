@file:OptIn(ExperimentalMaterial3Api::class)

package android.suhareb.teacher.desk.ui.screens

import android.suhareb.teacher.desk.logic.LocaleComparator
import android.suhareb.teacher.desk.logic.RankedStudent
import android.suhareb.teacher.desk.logic.averageAttendancePercent
import android.suhareb.teacher.desk.logic.distinctNotBlank
import android.suhareb.teacher.desk.logic.fmt1
import android.suhareb.teacher.desk.logic.initialsOf
import android.suhareb.teacher.desk.logic.rankings
import android.suhareb.teacher.desk.ui.AppCard
import android.suhareb.teacher.desk.ui.AppViewModel
import android.suhareb.teacher.desk.ui.Dropdown
import android.suhareb.teacher.desk.ui.Opt
import android.suhareb.teacher.desk.ui.StatCard
import android.suhareb.teacher.desk.ui.Tab
import android.suhareb.teacher.desk.ui.TonalAction
import android.suhareb.teacher.desk.ui.toOpts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun DashboardScreen(vm: AppViewModel) {
    val d = vm.data
    var fSchool by rememberSaveable { mutableStateOf("All") }
    var fClass by rememberSaveable { mutableStateOf("All") }
    var fSubject by rememberSaveable { mutableStateOf("All") }

    val schools = (d.teacher.schools + d.students.map { it.school }).distinctNotBlank().sortedWith(LocaleComparator)
    val classes = d.students.map { it.cls }.distinctNotBlank().sortedWith(LocaleComparator)
    val subjects = d.students.map { it.subject }.distinctNotBlank().sortedWith(LocaleComparator)
    val school = if (fSchool == "All" || fSchool in schools) fSchool else "All"
    val cls = if (fClass == "All" || fClass in classes) fClass else "All"
    val subject = if (fSubject == "All" || fSubject in subjects) fSubject else "All"

    val ranked = remember(d, school, cls, subject) { d.rankings(school, cls, subject) }
    val top = ranked.sortedByDescending { it.average }.take(5)
    val low = ranked.sortedBy { it.average }.take(5)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(
                            Modifier.size(60.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center,
                        ) { Text(initialsOf(d.teacher.name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                        Column(Modifier.weight(1f)) {
                            Text(d.teacher.name.trim(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(d.teacher.schools.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                            Text(d.teacher.subjects.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    OutlinedButton(
                        onClick = { vm.openTab(Tab.Profile) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary),
                    ) { Text("Edit Teacher Profile") }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard("Total Students", d.students.size.toString(), Modifier.weight(1f))
                    StatCard("Avg Attendance", "${d.averageAttendancePercent()}%", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard("Assessments Created", d.assessments.size.toString(), Modifier.weight(1f))
                    StatCard("Active Lessons", d.lessons.size.toString(), Modifier.weight(1f))
                }
            }
        }
        item {
            AppCard {
                Text("Student Performance Rankings", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Based on average percentage across recorded assessment results.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Dropdown("School", school, listOf(Opt("All", "All schools")) + schools.toOpts(), { fSchool = it }, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dropdown("Class", cls, listOf(Opt("All", "All classes")) + classes.toOpts(), { fClass = it }, Modifier.weight(1f))
                    Dropdown("Subject", subject, listOf(Opt("All", "All subjects")) + subjects.toOpts(), { fSubject = it }, Modifier.weight(1f))
                }
            }
        }
        item { RankingCard("Top 5 Highly Performing Students", top, good = true) }
        item { RankingCard("Top 5 Students Needing Support", low, good = false) }
    }
}

@Composable
private fun RankingCard(title: String, items: List<RankedStudent>, good: Boolean) {
    val tint = if (good) androidx.compose.ui.graphics.Color(0xFF2E9E62) else androidx.compose.ui.graphics.Color(0xFFD64560)
    AppCard {
        Text(title, style = MaterialTheme.typography.titleSmall, color = tint, fontWeight = FontWeight.SemiBold)
        if (items.isEmpty()) {
            Text(
                "No recorded results match these filters yet.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            items.forEachIndexed { i, x ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(x.student.name.ifBlank { "Unnamed student" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            "${x.student.cls.ifBlank { "No class" }} · ${x.student.subject.ifBlank { "No subject" }} · ${x.count} assessment${if (x.count == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("${fmt1(x.average)}%", style = MaterialTheme.typography.titleSmall, color = tint, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
