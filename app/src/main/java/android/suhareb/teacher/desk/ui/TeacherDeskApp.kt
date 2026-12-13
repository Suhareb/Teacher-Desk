@file:OptIn(ExperimentalMaterial3Api::class)

package android.suhareb.teacher.desk.ui

import android.suhareb.teacher.desk.R
import android.suhareb.teacher.desk.logic.initialsOf
import android.suhareb.teacher.desk.ui.screens.AttendanceScreen
import android.suhareb.teacher.desk.ui.screens.DashboardScreen
import android.suhareb.teacher.desk.ui.screens.ExamsScreen
import android.suhareb.teacher.desk.ui.screens.GradesScreen
import android.suhareb.teacher.desk.ui.screens.PlannerScreen
import android.suhareb.teacher.desk.ui.screens.ProfileScreen
import android.suhareb.teacher.desk.ui.screens.RosterScreen
import android.suhareb.teacher.desk.ui.screens.StudentDetailScreen
import android.suhareb.teacher.desk.ui.screens.UpdatePromptDialog
import android.suhareb.teacher.desk.ui.theme.TeacherDeskTheme
import android.suhareb.teacher.desk.ui.theme.bad
import android.suhareb.teacher.desk.ui.theme.good
import android.suhareb.teacher.desk.ui.theme.warn
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun tabIcon(t: Tab): ImageVector = when (t) {
    Tab.Dashboard -> Icons.Filled.Dashboard
    Tab.Roster -> Icons.Filled.People
    Tab.Attendance -> Icons.Filled.EventAvailable
    Tab.Grades -> Icons.Filled.Grade
    Tab.Exams -> Icons.Filled.Folder
    Tab.Planner -> Icons.AutoMirrored.Filled.MenuBook
    Tab.Profile -> Icons.Filled.Person
}

private fun drawerLabel(t: Tab): String = when (t) {
    Tab.Dashboard -> "Dashboard"
    Tab.Roster -> "Roster"
    Tab.Attendance -> "Attendance"
    Tab.Grades -> "Grades"
    Tab.Exams -> "Exam Archive"
    Tab.Planner -> "Lesson Planner"
    Tab.Profile -> "Profile"
}

@Composable
fun TeacherDeskApp(vm: AppViewModel) {
    val systemDark = isSystemInDarkTheme()
    val dark = vm.darkMode ?: systemDark

    val view = LocalView.current
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            val c = WindowCompat.getInsetsController(window, view)
            c.isAppearanceLightStatusBars = !dark
            c.isAppearanceLightNavigationBars = !dark
        }
    }

    TeacherDeskTheme(dark) {
        var splash by rememberSaveable { mutableStateOf(true) }
        if (splash) SplashScreen { splash = false } else AppShell(vm, dark, systemDark)
    }
}

/** The web-to-app wrapper showed a 4 second full-screen splash image; this keeps that behaviour. */
@Composable
private fun SplashScreen(onDone: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(4000)
        onDone()
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Image(
            painter = painterResource(R.drawable.splash),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
private fun AppShell(vm: AppViewModel, dark: Boolean, systemDark: Boolean) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val fileIO = rememberFileIO(vm)

    BackHandler(enabled = vm.tab != Tab.Dashboard && vm.studentDetailId == null) { vm.openTab(Tab.Dashboard) }
    BackHandler(enabled = vm.studentDetailId != null) { vm.closeStudent() }
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    val detailStudent = vm.studentDetailId?.let { id -> vm.data.students.firstOrNull { it.id == id } }
    val title = if (detailStudent != null) "Student Profile: ${detailStudent.name}" else vm.tab.title
    val subtitle = if (detailStudent != null) "${detailStudent.school} • ${detailStudent.cls} • ${detailStudent.subject}" else vm.tab.subtitle

    CompositionLocalProvider(LocalFileIO provides fileIO) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet {
                    Column(Modifier.padding(horizontal = 24.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("TeacherDesk", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text(vm.data.teacher.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Tab.values().forEach { t ->
                        NavigationDrawerItem(
                            label = { Text(drawerLabel(t)) },
                            icon = { Icon(tabIcon(t), contentDescription = null) },
                            selected = vm.tab == t && detailStudent == null,
                            onClick = { vm.openTab(t); scope.launch { drawerState.close() } },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
            },
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        },
                        navigationIcon = {
                            if (detailStudent != null) {
                                IconButton(onClick = { vm.closeStudent() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to roster") }
                            } else {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) { Icon(Icons.Filled.Menu, contentDescription = "Open menu") }
                            }
                        },
                        actions = {
                            when (vm.saveState) {
                                SaveState.Pending -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = warn(dark))
                                SaveState.Saved -> Icon(Icons.Filled.Check, contentDescription = "Saved locally", tint = good(dark), modifier = Modifier.size(20.dp))
                                SaveState.Error -> Icon(Icons.Filled.Error, contentDescription = "Save failed", tint = bad(dark), modifier = Modifier.size(20.dp))
                                SaveState.None -> {}
                            }
                            IconButton(onClick = { vm.toggleDark(systemDark) }) {
                                Icon(
                                    if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                    contentDescription = "Toggle light or dark mode",
                                    tint = if (dark) warn(true) else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box(
                                Modifier.padding(end = 12.dp).size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(initialsOf(vm.data.teacher.name), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium)
                            }
                        },
                    )
                },
                snackbarHost = { SnackbarHost(vm.snackbar) },
            ) { inner ->
                Box(Modifier.padding(inner).fillMaxSize()) {
                    key(vm.resetCounter) {
                        if (detailStudent != null) {
                            StudentDetailScreen(vm, detailStudent, dark)
                        } else when (vm.tab) {
                            Tab.Dashboard -> DashboardScreen(vm)
                            Tab.Roster -> RosterScreen(vm)
                            Tab.Attendance -> AttendanceScreen(vm)
                            Tab.Grades -> GradesScreen(vm, dark)
                            Tab.Exams -> ExamsScreen(vm)
                            Tab.Planner -> PlannerScreen(vm)
                            Tab.Profile -> ProfileScreen(vm)
                        }
                    }
                }
            }
        }

        ConfirmHost(vm.confirmRequest) { vm.dismissConfirm() }
        AlertHost(vm.alertMessage) { vm.dismissAlert() }
        BusyOverlay(vm.busy)
        UpdatePromptDialog(vm)
        if (vm.tutorialVisible) TutorialDialog(onClose = { vm.closeTutorial() })
    }
}

private val TUTORIAL_STEPS = listOf(
    "Welcome to TeacherDesk!" to "Manage your classes, track attendance, record grades, and plan lessons all in one place. Let's take a quick tour.",
    "1. Student Roster" to "Add students via the Advanced Form or Quick Add box. You can filter by class, and even use the Promotion tool at the bottom to move students to the next grade.",
    "2. Attendance & Grades" to "Track daily attendance and record scores. Grades are calculated automatically based on the maximum score. You can also view your class performance curve and export results.",
    "3. Lesson Planner" to "Organize your syllabus by subject. Create individual lesson plans, or use 'Bulk Add Topics' to paste an entire term's syllabus at once.",
)

@Composable
private fun TutorialDialog(onClose: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val (title, text) = TUTORIAL_STEPS[step]
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text)
                Text("${step + 1} of ${TUTORIAL_STEPS.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (step < TUTORIAL_STEPS.lastIndex) step++ else onClose() }) {
                Text(if (step == TUTORIAL_STEPS.lastIndex) "Finish" else "Next")
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Skip") } },
    )
}
