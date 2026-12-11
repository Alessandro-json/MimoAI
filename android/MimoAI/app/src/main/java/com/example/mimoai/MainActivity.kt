package com.example.mimoai

import android.os.Bundle

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

import com.example.mimoai.ui.CameraScreen
import com.example.mimoai.ui.VideoScreen
import com.example.mimoai.ui.theme.MimoAITheme

import android.util.Log
import com.example.mimoai.device.DeviceMonitor
import com.example.mimoai.network.NetworkMonitor

import androidx.lifecycle.lifecycleScope

import com.example.mimoai.network.EndpointMonitor

import kotlinx.coroutines.launch


class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        val deviceMonitor = DeviceMonitor(this)

        val snapshot = deviceMonitor.snapshot()

        Log.d(
            "MimoAI.Device",
            "Device snapshot: $snapshot"
        )

        val networkMonitor = NetworkMonitor(this)

        val networkSnapshot = networkMonitor.snapshot()

        Log.d(
            "MimoAI.Network",
            "Network snapshot: $networkSnapshot"
        )



        lifecycleScope.launch {

            val endpointMonitor = EndpointMonitor()

            val result = endpointMonitor.probeCloud()

            Log.d(
                "MimoAI.Network",
                "Cloud probe: $result"
            )
        }


        enableEdgeToEdge()

        setContent {

            MimoAITheme {
                VideoScreen()
            }
        }
    }
}