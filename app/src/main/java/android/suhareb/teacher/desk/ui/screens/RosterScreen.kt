@file:OptIn(ExperimentalMaterial3Api::class)

package android.suhareb.teacher.desk.ui.screens

import android.suhareb.teacher.desk.data.AppData
import android.suhareb.teacher.desk.data.markKey
import android.suhareb.teacher.desk.logic.LocaleComparator
import android.suhareb.teacher.desk.logic.activeStudents
import android.suhareb.teacher.desk.logic.allClasses
import android.suhareb.teacher.desk.logic.distinctNotBlank
import android.suhareb.teacher.desk.logic.fmt1
import android.suhareb.teacher.desk.logic.formatIsoDate
import android.suhareb.teacher.desk.logic.hasScore
import android.suhareb.teacher.desk.ui.AppCard
import android.suhareb.teacher.desk.ui.AppViewModel
import android.suhareb.teacher.desk.ui.ConfirmRequest
import android.suhareb.teacher.desk.ui.Dropdown
import android.suhareb.teacher.desk.ui.EmptyNote
import android.suhareb.teacher.desk.ui.FilledAction
import android.suhareb.teacher.desk.ui.FormDialog
import android.suhareb.teacher.desk.ui.Opt
import android.suhareb.teacher.desk.ui.SectionTitle
import android.suhareb.teacher.desk.ui.SuggestField
import android.suhareb.teacher.desk.ui.TonalAction
import android.suhareb.teacher.desk.ui.toOpts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun RosterScreen(vm: AppViewModel) {
    val d = vm.data
    var targetSchool by rememberSaveable { mutableStateOf("") }
    var targetClass by rememberSaveable { mutableStateOf("") }
    var targetSubject by rememberSaveable { mutableStateOf("") }
    var quickName by rememberSaveable { mutableStateOf("") }
    var viewFilter by rememberSaveable { mutableStateOf("All") }
    var search by rememberSaveable { mutableStateOf("") }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var showExport by rememberSaveable { mutableStateOf(false) }

    val schools = d.teacher.schools.ifEmpty { listOf("My School") }
    val school = if (targetSchool in schools) targetSchool else schools.first()
    val subject = if (targetSubject in d.teacher.subjects) targetSubject else d.teacher.subjects.firstOrNull().orEmpty()
    val classes = d.allClasses()
    val filterValue = if (viewFilter == "All" || viewFilter in classes) viewFilter else "All"

    val query = search.trim().lowercase()
    val filtered = d.students.filter { st ->
        st.isActive &&
            (filterValue == "All" || st.cls == filterValue) &&
            (query.isEmpty() || listOf(st.name, st.school, st.cls, st.subject).joinToString(" ").lowercase().contains(query))
    }

    fun submitQuick() {
        if (vm.addStudent(quickName, school, targetClass, subject)) quickName = ""
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            AppCard {
                SectionTitle("Quick-add target", "Select options below to target where quick-added students go")
                Dropdown("Target School", school, schools.toOpts(), { targetSchool = it }, Modifier.fillMaxWidth())
                SuggestField("Target Class / Grade", targetClass, { targetClass = it }, classes, Modifier.fillMaxWidth(), placeholder = "e.g. Grade 10 Math")
                Dropdown("Target Subject", subject, d.teacher.subjects.toOpts(), { targetSubject = it }, Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = quickName,
                    onValueChange = { quickName = it },
                    label = { Text("Type Student Name(s)") },
                    placeholder = { Text("e.g. John Doe (Press Enter to Add)...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitQuick() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                FilledAction("Add student", { submitQuick() }, Modifier.fillMaxWidth(), enabled = quickName.isNotBlank())
            }
        }
        item {
            AppCard {
                Dropdown(
                    "View Filter", filterValue,
                    listOf(Opt("All", "Show All Students")) + classes.map { Opt(it, "Class: $it") },
                    { viewFilter = it }, Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = search, onValueChange = { search = it }, singleLine = true,
                    label = { Text("Search students") },
                    placeholder = { Text("Name, school, class or subject...") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalAction("Export roster (.docx)", { showExport = true }, Modifier.weight(1f))
                    OutlinedButton(onClick = { showAdd = true }, Modifier.weight(1f)) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Advanced add")
                    }
                }
            }
        }
        if (filtered.isEmpty()) {
            item { EmptyNote("No students found. Try another search or use the quick-add box above.") }
        } else {
            itemsIndexed(filtered, key = { i, s -> "${s.id}_$i" }) { index, st ->
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Row(
                        Modifier.clickable { vm.openStudent(st.id) }.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${index + 1}.", Modifier.width(34.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(Modifier.weight(1f)) {
                            Text(st.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            Text(
                                "${st.school} · ${st.cls} · ${st.subject}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = {
                            vm.confirm(
                                ConfirmRequest(
                                    "Delete student",
                                    "Delete student “${st.name}”? This cannot be undone.",
                                    onConfirm = { vm.deleteStudent(st.id) },
                                )
                            )
                        }) { Icon(Icons.Filled.Delete, contentDescription = "Delete student ${st.name}", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        item { PromotionCard(vm) }
        item { NotPromotedCard(vm) }
    }

    if (showAdd) AddStudentDialog(vm, onClose = { showAdd = false })
    if (showExport) RosterExportDialog(vm, onClose = { showExport = false })
}

@Composable
private fun AddStudentDialog(vm: AppViewModel, onClose: () -> Unit) {
    val d = vm.data
    var name by remember { mutableStateOf("") }
    var school by remember { mutableStateOf(d.teacher.schools.firstOrNull() ?: "My School") }
    var subject by remember { mutableStateOf("") }
    var grade by remember { mutableStateOf("") }
    val schools = d.teacher.schools.ifEmpty { listOf("My School") }
    FormDialog(
        title = "Add New Student",
        confirmLabel = "Add Student",
        confirmEnabled = name.isNotBlank() && subject.isNotBlank() && grade.isNotBlank(),
        onConfirm = {
            if (vm.addStudent(name, school, grade, subject)) onClose()
        },
        onDismiss = onClose,
    ) {
        OutlinedTextField(name, { name = it }, label = { Text("Student Name") }, placeholder = { Text("e.g. John Doe") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Dropdown("School", school, schools.toOpts(), { school = it }, Modifier.fillMaxWidth())
        SuggestField("Subject", subject, { subject = it }, d.teacher.subjects, Modifier.fillMaxWidth(), placeholder = "e.g. Mathematics")
        SuggestField("Grade Level", grade, { grade = it }, d.allClasses(), Modifier.fillMaxWidth(), placeholder = "e.g. 10th Grade")
    }
}

@Composable
private fun RosterExportDialog(vm: AppViewModel, onClose: () -> Unit) {
    val d = vm.data
    val active = d.activeStudents()
    val schools = (d.teacher.schools + active.map { it.school }).distinctNotBlank().sortedWith(LocaleComparator)
    val classes = (d.teacher.classes + active.map { it.cls }).distinctNotBlank().sortedWith(LocaleComparator)
    val subjects = (d.teacher.subjects + active.map { it.subject }).distinctNotBlank().sortedWith(LocaleComparator)
    var school by remember { mutableStateOf("") }
    var klass by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    val count = active.count { it.school == school && it.cls == klass && it.subject == subject }
    FormDialog(
        title = "Export Student Roster",
        subtitle = "Choose all three filters before exporting. Only matching active students will be included.",
        confirmLabel = "Export .docx",
        confirmEnabled = school.isNotBlank() && klass.isNotBlank() && subject.isNotBlank(),
        onConfirm = { vm.exportRoster(school, klass, subject); onClose() },
        onDismiss = onClose,
    ) {
        Dropdown("School (required)", school, schools.toOpts(), { school = it }, Modifier.fillMaxWidth(), placeholder = "Choose school...")
        Dropdown("Class (required)", klass, classes.toOpts(), { klass = it }, Modifier.fillMaxWidth(), placeholder = "Choose class...")
        Dropdown("Subject (required)", subject, subjects.toOpts(), { subject = it }, Modifier.fillMaxWidth(), placeholder = "Choose subject...")
        Text(
            if (school.isNotBlank() && klass.isNotBlank() && subject.isNotBlank()) "$count matching student${if (count == 1) "" else "s"} will be exported."
            else "Select a school, class and subject.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PromotionCard(vm: AppViewModel) {
    val d = vm.data
    val active = d.activeStudents()
    val subjects = (d.teacher.subjects + active.map { it.subject }).distinctNotBlank().sortedWith(LocaleComparator)
    val classes = (d.teacher.classes + active.map { it.cls }).distinctNotBlank()

    var subjectSel by rememberSaveable { mutableStateOf("") }
    var sourceSel by rememberSaveable { mutableStateOf("") }
    var targetSel by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }

    val subject = if (subjectSel in subjects) subjectSel else ""
    val source = if (sourceSel in classes) sourceSel else classes.firstOrNull().orEmpty()
    val targets = d.teacher.classes.filter { it.isNotBlank() && it != source }
    val target = if (targetSel in targets) targetSel else targets.firstOrNull().orEmpty()
    val students = active.filter { it.cls == source && it.subject == subject }
    val excluded = remember(subject, source) { mutableStateMapOf<String, String>() }

    AppCard {
        SectionTitle(
            "Promote Students",
            "Promote everyone in a class except the students you select below. Students not promoted are kept in a separate history list with their reason and past results.",
        )
        Dropdown("Subject to promote", subject, subjects.toOpts(), { subjectSel = it }, Modifier.fillMaxWidth(), placeholder = "Choose a subject first")
        Dropdown("Class to promote from", source, classes.toOpts(), { sourceSel = it }, Modifier.fillMaxWidth())
        Dropdown("Promote to class", target, targets.toOpts(), { targetSel = it }, Modifier.fillMaxWidth())

        Text("Students not being promoted", style = MaterialTheme.typography.titleSmall)
        Text("Tick a student to exclude them from promotion, then choose the reason.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = search, onValueChange = { search = it }, singleLine = true,
            label = { Text("Search students not being promoted") }, modifier = Modifier.fillMaxWidth(),
        )
        when {
            d.teacher.subjects.isEmpty() && subjects.isEmpty() -> EmptyNote("Add subjects in Profile before promoting students.")
            classes.isEmpty() -> EmptyNote("Add classes in Profile and add students to a class before promoting.")
            subject.isEmpty() -> EmptyNote("Choose a subject first to see students enrolled in that subject and class.")
            students.isEmpty() -> EmptyNote("There are no active $subject students in this class.")
            else -> {
                val q = search.trim().lowercase()
                students.filter { q.isEmpty() || "${it.name} ${it.subject}".lowercase().contains(q) }.forEach { st ->
                    Column {
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (st.id in excluded) excluded.remove(st.id) else excluded[st.id] = "failed to pass"
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = st.id in excluded, onCheckedChange = {
                                if (it) excluded[st.id] = "failed to pass" else excluded.remove(st.id)
                            })
                            Column(Modifier.weight(1f)) {
                                Text(st.name.ifBlank { "Unnamed student" })
                                Text(st.subject.ifBlank { "No subject" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (st.id in excluded) {
                            Dropdown(
                                "Reason not promoted", excluded[st.id] ?: "failed to pass",
                                listOf(Opt("failed to pass", "Failed to pass"), Opt("left class", "Left class")),
                                { excluded[st.id] = it }, Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 8.dp),
                            )
                        }
                    }
                }
            }
        }
        FilledAction("Promote students", onClick = {
            when {
                subject.isEmpty() -> vm.showAlert("Choose a subject to promote first.")
                source.isEmpty() -> vm.showAlert("Choose a class to promote from.")
                target.isEmpty() || target == source || target !in d.teacher.classes ->
                    vm.showAlert("Choose a different destination class from the classes listed in Profile.")
                students.isEmpty() -> vm.showAlert("There are no active $subject students in the selected source class.")
                else -> {
                    val picked = excluded.filterKeys { id -> students.any { it.id == id } }.toMap()
                    val promoted = students.size - picked.size
                    vm.confirm(
                        ConfirmRequest(
                            "Promote students?",
                            "Promote $promoted $subject student(s) from $source to $target? Their subject will remain $subject. ${picked.size} student(s) will be placed on the Not Promoted list.",
                            confirmLabel = "Promote", destructive = false,
                            onConfirm = {
                                val msg = vm.promote(subject, source, target, picked)
                                excluded.clear()
                                vm.showAlert(msg)
                            },
                        )
                    )
                }
            }
        }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun NotPromotedCard(vm: AppViewModel) {
    val d = vm.data
    val records = d.notPromoted
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionTitle("Not Promoted Students", "Students recorded as not promoted, including their reason and available assessment history.")
            }
            AssistChip(onClick = {}, label = { Text("${records.size} student${if (records.size == 1) "" else "s"}") })
        }
        if (records.isEmpty()) {
            EmptyNote("No students have been recorded here.")
        } else {
            records.asReversed().forEach { r ->
                val student = d.students.firstOrNull { it.id == r.studentId }
                val history = d.assessments.filter { a ->
                    a.school == r.school && a.subject == r.subject &&
                        d.marks[markKey(a.id, r.studentId)]?.let { it.hasScore() && it.max > 0 } == true
                }.sortedBy { it.id.toLongOrNull() ?: 0L }
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(r.name.ifBlank { student?.name ?: "Unnamed student" }, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${r.school} · ${r.subject.ifBlank { "No subject" }} · From ${r.sourceClass.ifBlank { "Unknown class" }}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            (if (r.reason == "left class") "Left class" else "Failed to pass") +
                                " · Recorded ${formatIsoDate(r.date) ?: "Date not recorded"}",
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary,
                        )
                        Text("Performance over time", style = MaterialTheme.typography.labelLarge)
                        if (history.isEmpty()) {
                            Text("No scored assessments found for this student yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            history.forEach { a ->
                                val m = d.marks[markKey(a.id, r.studentId)]!!
                                Row(Modifier.fillMaxWidth()) {
                                    Text(
                                        "${a.topic.ifBlank { "Assessment" }} · ${a.cls.ifBlank { r.sourceClass }}",
                                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                                    )
                                    Text("${fmt1(m.score!! / m.max * 100)}%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
