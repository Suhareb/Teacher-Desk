@file:OptIn(ExperimentalMaterial3Api::class)

package android.suhareb.teacher.desk.ui.screens

import android.suhareb.teacher.desk.logic.allClasses
import android.suhareb.teacher.desk.logic.allTopics
import android.suhareb.teacher.desk.logic.distinctNotBlank
import android.suhareb.teacher.desk.ui.AppCard
import android.suhareb.teacher.desk.ui.AppViewModel
import android.suhareb.teacher.desk.ui.ConfirmRequest
import android.suhareb.teacher.desk.ui.Dropdown
import android.suhareb.teacher.desk.ui.EmptyNote
import android.suhareb.teacher.desk.ui.FormDialog
import android.suhareb.teacher.desk.ui.HScroll
import android.suhareb.teacher.desk.ui.Opt
import android.suhareb.teacher.desk.ui.SuggestField
import android.suhareb.teacher.desk.ui.TonalAction
import android.suhareb.teacher.desk.ui.FilledAction
import android.suhareb.teacher.desk.ui.toOpts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun PlannerScreen(vm: AppViewModel) {
    val d = vm.data
    var search by rememberSaveable { mutableStateOf("") }
    var fClass by rememberSaveable { mutableStateOf("All") }
    var showLesson by rememberSaveable { mutableStateOf(false) }
    var showBulk by rememberSaveable { mutableStateOf(false) }

    val subjects = (d.teacher.subjects + d.lessons.map { it.subject }).distinctNotBlank()
    val subject = if (vm.plannerSubject == "All" || vm.plannerSubject in subjects) vm.plannerSubject else "All"
    val lessonClasses = d.lessons.flatMap { l -> l.classes + listOfNotNull(l.cls.ifBlank { null }) }.distinctNotBlank()
    val cls = if (fClass == "All" || fClass in lessonClasses) fClass else "All"
    val q = search.trim().lowercase()

    val filtered = d.lessons.filter { l ->
        val lc = if (l.classes.isNotEmpty()) l.classes else listOfNotNull(l.cls.ifBlank { null })
        (subject == "All" || l.subject == subject) &&
            (cls == "All" || cls in lc || (lc.isEmpty() && cls == "General")) &&
            (q.isEmpty() || listOf(l.title, l.notes, l.subject).any { it.lowercase().contains(q) })
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            AppCard {
                HScroll {
                    d.teacher.subjects.forEach { s ->
                        FilterChip(selected = subject == s, onClick = { vm.plannerSubject = s }, label = { Text(s) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalAction("Bulk Add Topics", { showBulk = true }, Modifier.weight(1f))
                    FilledAction("Create Lesson Plan", { showLesson = true }, Modifier.weight(1f))
                }
                OutlinedTextField(search, { search = it }, singleLine = true, label = { Text("Search topics") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dropdown("Subject", subject, listOf(Opt("All", "All subjects")) + subjects.toOpts(), { vm.plannerSubject = it }, Modifier.weight(1f))
                    Dropdown("Class", cls, listOf(Opt("All", "All classes")) + lessonClasses.toOpts(), { fClass = it }, Modifier.weight(1f))
                }
            }
        }
        if (filtered.isEmpty()) {
            item { EmptyNote("No topics match your search and filters.") }
        } else {
            items(filtered, key = { it.id + "_" + it.title }) { l ->
                val classesText = if (l.classes.isNotEmpty()) l.classes.joinToString(", ") else l.cls.ifBlank { "All Classes" }
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(l.subject, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(classesText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                vm.confirm(
                                    ConfirmRequest(
                                        "Delete lesson", "Delete lesson “${l.title}”? This cannot be undone.",
                                        onConfirm = { vm.deleteLesson(l.id) },
                                    )
                                )
                            }) { Icon(Icons.Filled.Delete, contentDescription = "Delete lesson ${l.title}", tint = MaterialTheme.colorScheme.error) }
                        }
                        Text(l.title, style = MaterialTheme.typography.titleMedium)
                        Text(l.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showLesson) LessonDialog(vm, bulk = false) { showLesson = false }
    if (showBulk) LessonDialog(vm, bulk = true) { showBulk = false }
}

@Composable
private fun LessonDialog(vm: AppViewModel, bulk: Boolean, onClose: () -> Unit) {
    val d = vm.data
    val subjects = d.teacher.subjects.ifEmpty { listOf("General") }
    val allClasses = d.allClasses().ifEmpty { listOf("Grade 10 Math") }
    var subject by remember { mutableStateOf(if (bulk && vm.plannerSubject in subjects) vm.plannerSubject else subjects.first()) }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var topics by remember { mutableStateOf("") }
    val checked = remember { mutableStateListOf(allClasses.first()) }

    FormDialog(
        title = if (bulk) "Bulk Add Lesson Topics" else "Create Lesson Plan",
        confirmLabel = if (bulk) "Add All Topics" else "Save Lesson Plan",
        confirmEnabled = if (bulk) topics.isNotBlank() else title.isNotBlank() && notes.isNotBlank(),
        onConfirm = {
            if (bulk) { if (vm.addBulkLessons(subject, topics, checked.toList())) onClose() }
            else { vm.addLesson(subject, title, notes, checked.toList()); onClose() }
        },
        onDismiss = onClose,
    ) {
        Dropdown("Subject", subject, subjects.toOpts(), { subject = it }, Modifier.fillMaxWidth())
        if (!bulk) SuggestField("Assessment Topic", title, { title = it }, d.allTopics(subject), Modifier.fillMaxWidth(), placeholder = "e.g. Quadratic Equations")
        Text("Target Classes / Grades", style = MaterialTheme.typography.labelLarge)
        allClasses.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = c in checked, onCheckedChange = { if (it) checked.add(c) else checked.remove(c) })
                Text(c)
            }
        }
        if (bulk) {
            OutlinedTextField(
                topics, { topics = it }, label = { Text("Topics (one topic per line)") },
                placeholder = { Text("Introduction to Algebra\nLinear Equations\nQuadratic Formulas") },
                minLines = 5, modifier = Modifier.fillMaxWidth(),
            )
            Text("Each line will be created as a separate lesson topic.", style = MaterialTheme.typography.bodySmall)
        } else {
            OutlinedTextField(notes, { notes = it }, label = { Text("Objectives / Notes") }, placeholder = { Text("Lesson summary...") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        }
    }
}
