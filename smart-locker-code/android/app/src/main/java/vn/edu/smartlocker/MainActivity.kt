package vn.edu.smartlocker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.edu.smartlocker.ui.SmartLockerAppRoot
import vn.edu.smartlocker.viewmodel.SmartLockerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val vm: SmartLockerViewModel = viewModel()
                SmartLockerAppRoot(vm)
            }
        }
    }
}
