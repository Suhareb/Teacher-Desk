package android.suhareb.teacher.desk

import android.os.Bundle
import android.suhareb.teacher.desk.ui.AppViewModel
import android.suhareb.teacher.desk.ui.TeacherDeskApp
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TeacherDeskApp(vm) }
    }

    override fun onStop() {
        vm.flushPendingSave()
        super.onStop()
    }
}
