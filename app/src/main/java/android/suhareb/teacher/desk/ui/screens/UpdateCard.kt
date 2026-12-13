@file:OptIn(ExperimentalMaterial3Api::class)

package android.suhareb.teacher.desk.ui.screens

import android.suhareb.teacher.desk.update.AppInfo
import android.suhareb.teacher.desk.logic.fmtMb
import android.suhareb.teacher.desk.ui.AppCard
import android.suhareb.teacher.desk.ui.AppViewModel
import android.suhareb.teacher.desk.ui.FilledAction
import android.suhareb.teacher.desk.ui.SectionTitle
import android.suhareb.teacher.desk.ui.Tab
import android.suhareb.teacher.desk.ui.TonalAction
import android.suhareb.teacher.desk.update.UpdateUi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Profile-screen card for checking GitHub for a newer version and installing it. */
@Composable
fun UpdateCard(vm: AppViewModel) {
    val version = AppInfo.versionName(LocalContext.current)
    AppCard {
        SectionTitle("App Updates", "Installed version $version. New versions are published on this app's GitHub Releases page.")
        when (val s = vm.updateUi) {
            is UpdateUi.Idle -> {
                if (!vm.updatesConfigured) {
                    Text("Update checking isn't set up in this build.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TonalAction("Check for updates", { vm.checkForUpdates() }, Modifier.fillMaxWidth())
            }
            is UpdateUi.Checking -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Checking GitHub…", style = MaterialTheme.typography.bodyMedium)
            }
            is UpdateUi.UpToDate -> {
                Text("You're up to date (version ${s.version}).", style = MaterialTheme.typography.bodyMedium)
                TonalAction("Check again", { vm.checkForUpdates() }, Modifier.fillMaxWidth())
            }
            is UpdateUi.Available -> {
                Text("Version ${s.info.version} is available (${fmtMb(s.info.sizeBytes)}).", style = MaterialTheme.typography.titleSmall)
                ReleaseNotes(s.info.notes)
                FilledAction("Download update", { vm.downloadUpdate() }, Modifier.fillMaxWidth())
            }
            is UpdateUi.Downloading -> {
                if (s.total > 0) {
                    LinearProgressIndicator(progress = { (s.done.toFloat() / s.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Text("Downloading ${s.info.version}… ${fmtMb(s.done)} of ${fmtMb(s.total)}", style = MaterialTheme.typography.bodyMedium)
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Downloading ${s.info.version}…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            is UpdateUi.Ready -> {
                Text("Version ${s.info.version} is downloaded and ready to install.", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Android will ask you to confirm the update. Your data stays on the device.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledAction("Install update", { vm.installUpdate() }, Modifier.fillMaxWidth())
            }
            is UpdateUi.Failed -> {
                Text(s.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                TonalAction(if (vm.hasPendingUpdate) "Try download again" else "Check again", {
                    if (vm.hasPendingUpdate) vm.downloadUpdate() else vm.checkForUpdates()
                }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ReleaseNotes(notes: String) {
    val text = notes.trim().take(500)
    if (text.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("What's new", style = MaterialTheme.typography.labelLarge)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Shown once per launch when the background check finds a newer release. */
@Composable
fun UpdatePromptDialog(vm: AppViewModel) {
    val s = vm.updateUi
    if (!vm.updatePrompt || s !is UpdateUi.Available) return
    AlertDialog(
        onDismissRequest = { vm.dismissUpdatePrompt() },
        title = { Text("Update available") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Teacher Desk ${s.info.version} is ready to download (${fmtMb(s.info.sizeBytes)}).")
                ReleaseNotes(s.info.notes)
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.openTab(Tab.Profile); vm.downloadUpdate() }) { Text("Update now") }
        },
        dismissButton = { TextButton(onClick = { vm.dismissUpdatePrompt() }) { Text("Later") } },
    )
}
