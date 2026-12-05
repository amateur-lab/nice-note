package lab.amateur.note.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import lab.amateur.note.presentation.navigation.NiceNoteApp
import lab.amateur.note.presentation.theme.NiceNoteTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NiceNoteTheme {
                NiceNoteApp()
            }
        }
    }
}
