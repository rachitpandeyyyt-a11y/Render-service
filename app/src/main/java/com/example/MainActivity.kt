package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.RojKitApp
import com.example.ui.RojKitViewModel
import com.example.ui.theme.RojKitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: RojKitViewModel = viewModel()
            val prefs by vm.preferences.collectAsStateWithLifecycle()
            RojKitTheme(darkTheme = prefs.darkTheme) {
                RojKitApp(vm = vm)
            }
        }
    }
}
