package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.data.ai.configureAppCheck
import com.example.ui.navigation.SmartWhiteboardApp

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Initialize Firebase App Check before any Firebase service or ViewModel creation
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            SmartWhiteboardApp(
                onShowToast = { msg ->
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}
