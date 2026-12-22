package com.arybishal.techkura

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.arybishal.techkura.ui.Notify
import com.arybishal.techkura.ui.TechKuraApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notify.schedulePriceChecks(this)
        val open = intent?.getStringExtra("open") ?: ""
        setContent { TechKuraApp(open) }
    }
}
