package com.summora.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private var pendingAskAiQuery by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractAskAiQuery(intent)

        enableEdgeToEdge()
        setContent {
            SummoraApp(initialAskAiQuery = pendingAskAiQuery)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractAskAiQuery(intent)
    }

    private fun extractAskAiQuery(intent: Intent?) {
        if (intent?.action == "com.summora.app.ACTION_ASK_AI") {
            val query = intent.getStringExtra("com.summora.app.EXTRA_SELECTED_TEXT")
            if (!query.isNullOrBlank()) {
                pendingAskAiQuery = query
            }
        }
    }
}
