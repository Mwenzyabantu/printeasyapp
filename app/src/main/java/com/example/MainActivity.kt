package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.firebase.configureAppCheck
import com.example.ui.ShopOwnerApp
import com.example.ui.theme.PrintEasyTheme
import com.example.viewmodel.ShopOwnerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            PrintEasyTheme {
                val vm: ShopOwnerViewModel = viewModel()
                ShopOwnerApp(viewModel = vm)
            }
        }
    }
}
