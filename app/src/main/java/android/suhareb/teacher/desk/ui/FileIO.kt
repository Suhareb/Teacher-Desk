package android.suhareb.teacher.desk.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lets any screen ask for a file to be picked. (Saving/sharing goes through AppViewModel.outbox.) */
class FileIO(val pick: (Array<String>, (Uri) -> Unit) -> Unit)

val LocalFileIO = staticCompositionLocalOf<FileIO> { error("FileIO not provided") }

private fun shareFile(context: Context, out: OutFile) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out.file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = out.mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, out.title)
        putExtra(Intent.EXTRA_TEXT, out.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, out.title))
}

/** Creates the system file pickers and routes the view model's outgoing files (save or share). */
@Composable
fun rememberFileIO(vm: AppViewModel): FileIO {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingSave by remember { mutableStateOf<OutFile?>(null) }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val out = pendingSave
        pendingSave = null
        if (uri != null && out != null) {
            scope.launch {
                val r = withContext(Dispatchers.IO) {
                    runCatching {
                        val stream = context.contentResolver.openOutputStream(uri) ?: error("Could not open the destination.")
                        stream.use { o -> out.file.inputStream().use { it.copyTo(o) } }
                    }
                }
                r.onSuccess { vm.toast("Saved ${out.name}") }
                    .onFailure { vm.showAlert("Could not save the file: ${it.message ?: it}") }
            }
        }
    }

    var pickCallback by remember { mutableStateOf<((Uri) -> Unit)?>(null) }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val cb = pickCallback
        pickCallback = null
        if (uri != null) cb?.invoke(uri)
    }

    val outbox = vm.outbox
    LaunchedEffect(outbox) {
        val out = outbox ?: return@LaunchedEffect
        vm.outboxHandled()
        if (out.share) {
            runCatching { shareFile(context, out) }.onFailure { vm.showAlert("Could not open the share sheet: ${it.message ?: it}") }
        } else {
            pendingSave = out
            saveLauncher.launch(out.name)
        }
    }

    return remember {
        FileIO { mimes, cb ->
            pickCallback = cb
            openLauncher.launch(mimes)
        }
    }
}
