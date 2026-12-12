package ru.rbarty.ymusence

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import ru.rbarty.ymusence.ui.YMusenceApp
import ru.rbarty.ymusence.ui.theme.YMusenceTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { YMusenceTheme { YMusenceApp() } }
    }
}
