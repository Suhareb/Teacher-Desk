@file:OptIn(ExperimentalMaterial3Api::class)

package android.suhareb.teacher.desk.ui.screens

import android.suhareb.teacher.desk.ui.AppCard
import android.suhareb.teacher.desk.ui.AppViewModel
import android.suhareb.teacher.desk.ui.ConfirmRequest
import android.suhareb.teacher.desk.ui.DangerAction
import android.suhareb.teacher.desk.ui.FilledAction
import android.suhareb.teacher.desk.ui.LocalFileIO
import android.suhareb.teacher.desk.ui.SectionTitle
import android.suhareb.teacher.desk.ui.TonalAction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private val CLEAR_CHOICES = listOf(
    Triple("students", "Students", "Student records and the not-promoted list"),
    Triple("attendance", "Attendance", "All saved attendance records"),
    Triple("assessments", "Assessments and marks", "Assessment records and student scores"),
    Triple("lessons", "Lessons and planner", "Saved lesson and planner entries"),
    Triple("examDocuments", "Exam archive", "Uploaded DOCX exams and their archive details"),
    Triple("profile", "Teacher profile and settings", "Name, schools, subjects, classes and assessment types"),
)

@Composable
fun ProfileScreen(vm: AppViewModel) {
    val t = vm.data.teacher
    val fileIO = LocalFileIO.current
    var name by remember(t) { mutableStateOf(t.name) }
    var schools by remember(t) { mutableStateOf(t.schools.joinToString(", ")) }
    var subjects by remember(t) { mutableStateOf(t.subjects.joinToString(", ")) }
    var classes by remember(t) { mutableStateOf(t.classes.joinToString(", ")) }
    var types by remember(t) { mutableStateOf(t.assessmentTypes.joinToString(", ")) }
    var showClear by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppCard {
            Text(t.name.ifBlank { "Your profile" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Teacher Profile & Settings", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(name, { name = it }, label = { Text("Full Name") }, placeholder = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                schools, { schools = it }, label = { Text("School Name(s) (comma separated)") },
                supportingText = { Text("You can enter multiple schools separated by commas.") },
                placeholder = { Text("e.g. Oakridge Academy, West High School") }, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                subjects, { subjects = it }, label = { Text("Subjects Taught (comma separated)") },
                placeholder = { Text("e.g. Mathematics, Physics, Chemistry") }, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                types, { types = it }, label = { Text("Assessment Types (comma separated)") },
                supportingText = { Text("These types become the selectable recommendations when creating an assessment.") },
                placeholder = { Text("e.g. Class Test, Quiz, Midterm Exam") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                classes, { classes = it }, label = { Text("Classes or Grades Taught (comma separated)") },
                supportingText = { Text("These classes and subjects will sync as suggestions across your roster, assessments, lesson planner, and exam archive.") },
                placeholder = { Text("e.g. Grade 10 Math, Grade 11 Physics") }, modifier = Modifier.fillMaxWidth(),
            )
            FilledAction("Save Profile Settings", { vm.saveProfile(name, schools, subjects, classes, types) }, Modifier.fillMaxWidth())
        }

        AppCard {
            SectionTitle("App Help", "Take the guided tour again to refresh your memory on app features.")
            TonalAction("Replay Tutorial", { vm.showTutorial() })
        }

        UpdateCard(vm)

        AppCard {
            SectionTitle("Data Backup & Restore", "Export your entire workspace data as a JSON file or restore from a previous backup.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TonalAction("Download JSON", { vm.exportJson(false) }, Modifier.weight(1f))
                TonalAction("Share JSON", { vm.exportJson(true) }, Modifier.weight(1f))
            }
            OutlinedButton(onClick = {
                fileIO.pick(arrayOf("application/json", "text/plain", "application/octet-stream")) { uri ->
                    vm.confirm(
                        ConfirmRequest(
                            "Import backup?",
                            "This replaces the data currently stored in TeacherDesk with the contents of the backup file. Export a backup first if you may need the current data.",
                            confirmLabel = "Import", destructive = true,
                            onConfirm = { vm.importJson(uri) },
                        )
                    )
                }
            }, Modifier.fillMaxWidth()) { Text("Import Data (.json)") }
        }

        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Danger Zone", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                Text(
                    "Permanently clear all students, attendance, assessments, marks, lessons, and teacher profile settings stored by TeacherDesk on this device.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DangerAction("Clear App Data", { showClear = true })
            }
        }

        OutlinedButton(onClick = { showAbout = true }, Modifier.fillMaxWidth()) { Text("About TeacherDesk") }
        Spacer(Modifier.height(8.dp))
    }

    if (showClear) ClearDataDialog(vm) { showClear = false }
    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("About TeacherDesk") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Teacher Desk For Android", style = MaterialTheme.typography.titleSmall)
                    Text("Teacher Desk For Android is an app created by Suhail Salim to help teachers who teach at multiple schools manage their student information, results and data.")
                    Text("Contact or WhatsApp: 0743546710.")
                    Text("All rights reserved.")
                    Text("向内求，见真实的自己", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun ClearDataDialog(vm: AppViewModel, onClose: () -> Unit) {
    var seconds by remember { mutableIntStateOf(10) }
    val chosen = remember { mutableStateListOf<String>() }
    LaunchedEffect(Unit) {
        while (seconds > 0) { delay(1000); seconds-- }
    }
    val ready = seconds == 0
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Choose data to delete") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("This action cannot be undone. Export a JSON backup first if you may need this information later.", style = MaterialTheme.typography.bodySmall)
                if (!ready) {
                    Text("Please wait $seconds seconds before choosing what to delete…", color = MaterialTheme.colorScheme.error)
                } else {
                    Text("You can now choose exactly which data to delete. Unselected data will be kept.", style = MaterialTheme.typography.bodySmall)
                    Text("Select the data you want to permanently delete:", style = MaterialTheme.typography.labelLarge)
                    CLEAR_CHOICES.forEach { (key, label, desc) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = key in chosen, onCheckedChange = { if (it) chosen.add(key) else chosen.remove(key) })
                            Column {
                                Text(label, fontWeight = FontWeight.SemiBold)
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ready && chosen.isNotEmpty(),
                onClick = { vm.clearData(chosen.toSet()); onClose() },
            ) {
                Text(
                    when {
                        !ready -> "Please wait…"
                        chosen.isEmpty() -> "Choose data first"
                        else -> "Delete selected data (${chosen.size})"
                    },
                    color = if (ready && chosen.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
