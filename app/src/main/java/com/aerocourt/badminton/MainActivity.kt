package com.aerocourt.badminton

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import com.aerocourt.badminton.ui.AeroCourtScreen
import com.aerocourt.badminton.ui.SwingAnalyzerViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: SwingAnalyzerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            var hasPermission by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                )
            }

            val launcher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                hasPermission = granted
            }

            LaunchedEffect(Unit) {
                if (!hasPermission) {
                    launcher.launch(Manifest.permission.CAMERA)
                }
            }

            MaterialTheme(colorScheme = darkColorScheme()) {
                AeroCourtScreen(
                    hasCameraPermission = hasPermission,
                    onRequestCameraPermission = { launcher.launch(Manifest.permission.CAMERA) },
                    viewModel = viewModel
                )
            }
        }
    }
}
