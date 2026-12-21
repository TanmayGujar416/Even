package com.even.tracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.even.tracker.ui.home.HomeScreen
import com.even.tracker.ui.home.HomeViewModel
import com.even.tracker.ui.theme.EvenTheme

class MainActivity : ComponentActivity() {

    private val homeViewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EvenTheme {
                HomeScreen(viewModel = homeViewModel)
            }
        }
    }
}
