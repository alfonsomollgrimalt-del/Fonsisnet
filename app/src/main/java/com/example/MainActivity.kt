package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.ParteScreen
import com.example.ui.ParteViewModel
import com.example.ui.theme.PartePruebaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PartePruebaTheme {
                val viewModel: ParteViewModel = viewModel()
                ParteScreen(viewModel = viewModel)
            }
        }
    }
}
