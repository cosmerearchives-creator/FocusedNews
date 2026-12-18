package com.focusednews.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.focusednews.app.ui.SearchScreen
import com.focusednews.app.ui.theme.FocusedNewsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FocusedNewsTheme {
                SearchScreen()
            }
        }
    }
}
