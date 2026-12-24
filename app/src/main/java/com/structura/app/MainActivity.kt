package com.structura.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import com.structura.app.analysis.frame.FrameAnalysisController
import com.structura.app.analysis.frame.FrameAnalysisScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val controller = remember { FrameAnalysisController(applicationContext) }
                FrameAnalysisScreen(controller = controller)
            }
        }
    }
}
