@file:OptIn(ExperimentalMaterial3Api::class)

package android.suhareb.teacher.desk.ui.screens

import android.suhareb.teacher.desk.logic.activeStudents
import android.suhareb.teacher.desk.logic.allClasses
import android.suhareb.teacher.desk.logic.todayLocal
import android.suhareb.teacher.desk.ui.AppCard
import android.suhareb.teacher.desk.ui.AppViewModel
import android.suhareb.teacher.desk.ui.Dropdown
import android.suhareb.teacher.desk.ui.EmptyNote
import android.suhareb.teacher.desk.ui.FilledAction
import android.suhareb.teacher.desk.ui.Opt
import android.suhareb.teacher.desk.ui.TonalAction
import android.suhareb.teacher.desk.ui.toOpts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private val utcFormat get() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

@Composable
fun AttendanceScreen(vm: AppViewModel) {
    val d = vm.data
    var date by rememberSaveable { mutableStateOf(todayLocal()) }
    var fSchool by rememberSaveable { mutableStateOf("All") }
    var fClass by rememberSaveable { mutableStateOf("All") }
    var fSubject by rememberSaveable { mutableStateOf("All") }
    var showPicker by rememberSaveable { mutableStateOf(false) }

    val schools = d.teacher.schools.ifEmpty { listOf("My School") }
    val classes = d.allClasses()
    val subjects = d.teacher.subjects.ifEmpty { listOf("General") }
    val school = if (fSchool == "All" || fSchool in schools) fSchool else "All"
    val cls = if (fClass == "All" || fClass in classes) fClass else "All"
    val subject = if (fSubject == "All" || fSubject in subjects) fSubject else "All"

    val filtered = d.activeStudents().filter {
        (school == "All" || it.school == school) && (cls == "All" || it.cls == cls) && (subject == "All" || it.subject == subject)
    }
    val day = d.attendance[date] ?: emptyMap()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            AppCard {
                OutlinedButton(onClick = { showPicker = true }, Modifier.fillMaxWidth()) { Text("Date: $date") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalAction("Mark All Present", { vm.markAll(date, filtered.map { it.id }, "Present") }, Modifier.weight(1f))
                    FilledAction("Save Attendance", { vm.saveAttendance() }, Modifier.weight(1f))
                }
                Dropdown("Filter School", school, listOf(Opt("All", "All Schools")) + schools.toOpts(), { fSchool = it }, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dropdown("Filter Class / Grade", cls, listOf(Opt("All", "All Classes")) + classes.toOpts(), { fClass = it }, Modifier.weight(1f))
                    Dropdown("Filter Subject", subject, listOf(Opt("All", "All Subjects")) + subjects.toOpts(), { fSubject = it }, Modifier.weight(1f))
                }
            }
        }
        if (filtered.isEmpty()) {
            item { EmptyNote("No students match the selected filters.") }
        } else {
            itemsIndexed(filtered, key = { i, s -> "${s.id}_$i" }) { index, st ->
                val status = day[st.id] ?: "Present"
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${index + 1}. ${st.name}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${st.school.ifBlank { "My School" }} · ${st.cls.ifBlank { "-" }} · ${st.subject.ifBlank { "-" }}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Present", "Absent", "Late").forEach { option ->
                                FilterChip(
                                    selected = status == option,
                                    onClick = { vm.setAttendance(date, st.id, option) },
                                    label = { Text(option) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = when (option) {
                                            "Present" -> MaterialTheme.colorScheme.primaryContainer
                                            "Absent" -> MaterialTheme.colorScheme.errorContainer
                                            else -> MaterialTheme.colorScheme.tertiaryContainer
                                        },
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = runCatching { utcFormat.parse(date)?.time }.getOrNull())
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = utcFormat.format(java.util.Date(it)) }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}
