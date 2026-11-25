package com.example.mapdroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.mapdroid.ui.MapScreen
import com.example.mapdroid.ui.theme.MapdroidTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MapdroidTheme {
                MapScreen(viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.mapController.onStart()
    }

    override fun onResume() {
        super.onResume()
        viewModel.mapController.onResume()
        viewModel.onResume()
    }

    override fun onPause() {
        viewModel.onPause()
        viewModel.mapController.onPause()
        super.onPause()
    }

    override fun onStop() {
        viewModel.mapController.onStop()
        super.onStop()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        viewModel.mapController.onLowMemory()
    }
}
