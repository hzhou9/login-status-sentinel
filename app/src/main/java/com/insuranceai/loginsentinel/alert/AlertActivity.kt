package com.insuranceai.loginsentinel.alert

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.insuranceai.loginsentinel.data.MonitorStateStore
import com.insuranceai.loginsentinel.data.MonitorUiState
import com.insuranceai.loginsentinel.service.PollingForegroundService
import com.insuranceai.loginsentinel.ui.theme.LoginSentinelTheme
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class AlertActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        setContent {
            LoginSentinelTheme {
                val state by MonitorStateStore.state().collectAsStateWithLifecycle()
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    AlertScreen(
                        state = state,
                        onAcknowledge = { acknowledgeAlert() }
                    )
                }
            }
        }
    }

    private fun acknowledgeAlert() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, PollingForegroundService::class.java).apply {
                action = PollingForegroundService.ACTION_ACKNOWLEDGE_ALERT
            }
        )
        finish()
    }
}

@Composable
private fun AlertScreen(state: MonitorUiState, onAcknowledge: () -> Unit) {
    val formatter = rememberFormatter()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Logged out detected",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                text = "Last updated: ${state.lastUpdatedAt?.let { formatter.format(it) } ?: "—"}",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 16.dp)
            )
            Text(
                text = "Endpoint: ${state.endpointUrl}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                text = state.lastErrorMessage?.let { "Error: $it" } ?: "Status code: ${state.lastResponseCode ?: "—"}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Button(onClick = onAcknowledge) {
            Text(text = "Acknowledge and Silence")
        }
    }
}

@Composable
private fun rememberFormatter(): DateTimeFormatter = remember {
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        .withZone(ZoneId.systemDefault())
}
