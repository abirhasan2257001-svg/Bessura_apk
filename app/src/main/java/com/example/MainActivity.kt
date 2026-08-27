package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.ui.BesuraMainApp
import com.example.ui.BesuraMainViewModel
import com.example.ui.theme.BesuraDeepBlack
import com.example.ui.theme.BesuraTheme

class MainActivity : ComponentActivity() {

    private val viewModel: BesuraMainViewModel by viewModels {
        val app = application as BesuraApplication
        BesuraMainViewModel.provideFactory(
            repository = app.repository,
            playerController = app.playerController
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            BesuraTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BesuraDeepBlack
                ) {
                    BesuraMainApp(viewModel = viewModel)
                }
            }
        }
    }
}
