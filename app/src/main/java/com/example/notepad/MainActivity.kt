package com.example.notepad

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.notepad.ui.NoteViewModel
import com.example.notepad.ui.NotepadApp

class MainActivity : ComponentActivity() {

    private var incoming by mutableStateOf<Incoming?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only handle the launch intent once (not again after rotation).
        if (savedInstanceState == null) incoming = parseIntent(intent)
        setContent {
            val noteViewModel: NoteViewModel = viewModel()
            NotepadApp(
                viewModel = noteViewModel,
                incoming = incoming,
                onIncomingHandled = { incoming = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseIntent(intent)?.let { incoming = it }
    }

    private fun parseIntent(intent: Intent?): Incoming? {
        intent ?: return null
        return when (intent.action) {
            Intent.ACTION_VIEW, Intent.ACTION_EDIT ->
                intent.data?.let { Incoming(uri = it) }

            Intent.ACTION_SEND -> {
                val stream: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                when {
                    stream != null -> Incoming(uri = stream)
                    text != null -> Incoming(
                        text = text,
                        title = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                    )
                    else -> null
                }
            }

            else -> null
        }
    }
}
