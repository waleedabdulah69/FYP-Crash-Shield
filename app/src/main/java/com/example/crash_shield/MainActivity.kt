package com.example.crash_shield

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.crash_shield.navigation.CrashShieldNavGraph
import com.example.crash_shield.ui.theme.Crash_ShieldTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Crash_ShieldTheme {
                CrashShieldNavGraph()
            }
        }
    }
}