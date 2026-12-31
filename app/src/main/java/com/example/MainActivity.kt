package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.BuildxApp
import com.example.ui.BuildxViewModel
import com.example.ui.theme.BuildxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemNight = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        window.decorView.setBackgroundColor(
            if (systemNight) AndroidColor.parseColor("#110712") else AndroidColor.parseColor("#FFF5FA")
        )
        enableEdgeToEdge(
            statusBarStyle = if (systemNight) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = if (systemNight) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        setContent {
            val vm: BuildxViewModel = viewModel()
            val isDarkTheme by vm.isDarkTheme.collectAsStateWithLifecycle()
            val lastAppliedDark = remember { booleanArrayOf(systemNight) }
            LaunchedEffect(isDarkTheme) {
                window.decorView.setBackgroundColor(
                    if (isDarkTheme) AndroidColor.parseColor("#110712") else AndroidColor.parseColor("#FFF5FA")
                )
                if (isDarkTheme != lastAppliedDark[0]) {
                    lastAppliedDark[0] = isDarkTheme
                    enableEdgeToEdge(
                        statusBarStyle = if (isDarkTheme) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        navigationBarStyle = if (isDarkTheme) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    )
                }
            }
            BuildxTheme(darkTheme = isDarkTheme) {
                BuildxApp(vm = vm)
            }
        }
    }
}
