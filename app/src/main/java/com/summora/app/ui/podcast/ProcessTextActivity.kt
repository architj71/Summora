package com.summora.app.ui.podcast

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.summora.app.MainActivity

class ProcessTextActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val selectedText = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim()

        if (!selectedText.isNullOrBlank()) {
            val mainIntent = Intent(this, MainActivity::class.java).apply {
                action = ACTION_ASK_AI
                putExtra(EXTRA_SELECTED_TEXT, selectedText)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            startActivity(mainIntent)
        }

        finish()
    }

    companion object {
        const val ACTION_ASK_AI = "com.summora.app.ACTION_ASK_AI"
        const val EXTRA_SELECTED_TEXT = "com.summora.app.EXTRA_SELECTED_TEXT"
    }
}
