package com.spense.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.spense.app.sms.TransactionNotifications
import com.spense.app.ui.SpenseApp
import com.spense.app.ui.SpenseTheme

class MainActivity : ComponentActivity() {
    private var requestedEntry by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        requestedEntry = intent.entryId()
        setContent {
            SpenseTheme {
                SpenseApp(
                    repository = (application as SpenseApplication).repository,
                    requestedEntry = requestedEntry,
                    onEntryConsumed = { requestedEntry = null; intent.removeExtra(TransactionNotifications.ENTRY_ID) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedEntry = intent.entryId()
    }

    private fun Intent.entryId() = getLongExtra(TransactionNotifications.ENTRY_ID, -1).takeIf { it > 0 }
}
