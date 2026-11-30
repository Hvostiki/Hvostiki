package com.bobryanskiy.hvostiki

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.core.ui.theme.AppTheme
import com.bobryanskiy.hvostiki.core.viewmodel.SessionViewModel
import com.bobryanskiy.hvostiki.presentation.navigation.AppNavGraph
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val sessionViewModel: SessionViewModel by viewModels()

    @Inject
    lateinit var logger: AppLogger

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                AppNavGraph(
                    sessionViewModel = sessionViewModel
                )
            }
        }
    }
}
