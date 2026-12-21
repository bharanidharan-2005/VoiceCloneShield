package com.voxaegis.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.voxaegis.app.navigation.VoxAegisNavHost
import com.voxaegis.app.presentation.theme.VoxAegisTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VoxAegisTheme {
                VoxAegisNavHost()
            }
        }
    }
}
