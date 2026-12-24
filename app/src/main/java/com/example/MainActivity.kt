package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.example.indicator.HoshdarIndicatorEngine
import com.example.service.Mt5BridgeClient
import com.example.ui.MainTerminalScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.TerminalBackground

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                val coroutineScope = rememberCoroutineScope()
                val mt5Client = remember { Mt5BridgeClient(coroutineScope) }
                val indicatorEngine = remember { HoshdarIndicatorEngine() }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = TerminalBackground
                ) {
                    MainTerminalScreen(
                        client = mt5Client,
                        indicatorEngine = indicatorEngine
                    )
                }
            }
        }
    }
}
