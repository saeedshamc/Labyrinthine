package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import com.example.data.AppDatabase
import com.example.data.ProgressRepository
import com.example.ui.maze.MazeScreen
import com.example.ui.maze.MazeViewModel
import com.example.ui.maze.MazeViewModelFactory
import com.example.ui.theme.MyApplicationTheme
import com.example.util.SoundManager

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        val database = AppDatabase.getDatabase(applicationContext)
        val progressDao = database.progressDao()
        val repository = ProgressRepository(progressDao)

        val viewModelFactory = MazeViewModelFactory(application, repository)
        val viewModel = ViewModelProvider(this, viewModelFactory)[MazeViewModel::class.java]

        setContent {
            MyApplicationTheme(darkTheme = viewModel.isDarkTheme) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets(0, 0, 0, 0)
                ) { _ ->
                    MazeScreen(viewModel = viewModel)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        SoundManager.setAppForeground(true)
    }

    override fun onPause() {
        super.onPause()
        SoundManager.setAppForeground(false)
    }

    override fun onDestroy() {
        if (isFinishing) {
            SoundManager.release()
        }
        super.onDestroy()
    }
}
