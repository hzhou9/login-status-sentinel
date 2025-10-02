package com.insuranceai.loginsentinel.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.insuranceai.loginsentinel.R
import com.insuranceai.loginsentinel.data.LoginState
import com.insuranceai.loginsentinel.data.MonitorStateStore
import com.insuranceai.loginsentinel.data.MonitorUiState
import com.insuranceai.loginsentinel.service.PollingForegroundService
import com.insuranceai.loginsentinel.ui.theme.LoginSentinelTheme
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ContextCompat.startForegroundService(this, PollingForegroundService.buildStartIntent(this))
        requestNotificationPermissionIfNeeded()

        setContent {
            LoginSentinelTheme {
                val state by MonitorStateStore.state().collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }
                val coroutineScope = rememberCoroutineScope()
                var showEndpointDialog by remember { mutableStateOf(false) }
                var endpointField by remember { mutableStateOf(TextFieldValue(state.endpointUrl)) }

                val context = LocalContext.current

                val alarmPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    uri?.let {
                        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                        try {
                            context.contentResolver.takePersistableUriPermission(it, flags)
                        } catch (ignored: SecurityException) {
                            // Best effort: continue without persistable access
                        }
                        ContextCompat.startForegroundService(
                            context,
                            Intent(context, PollingForegroundService::class.java).apply {
                                action = PollingForegroundService.ACTION_UPDATE_ALARM
                                putExtra(PollingForegroundService.EXTRA_ALARM_URI, it.toString())
                            }
                        )
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Alarm sound updated")
                        }
                    }
                }

                val readAudioPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        alarmPickerLauncher.launch(arrayOf("audio/*"))
                    }
                }

                @OptIn(ExperimentalMaterial3Api::class)
                Scaffold(
                    topBar = {
                        TopAppBar(title = { Text(stringResource(id = R.string.app_name)) })
                    },
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { innerPadding ->
                    MainScreen(
                        state = state,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(16.dp),
                        onRefresh = {
                            ContextCompat.startForegroundService(
                                context,
                                Intent(context, PollingForegroundService::class.java).apply {
                                    action = PollingForegroundService.ACTION_FORCE_POLL
                                }
                            )
                        },
                        onChangeEndpoint = {
                            endpointField = TextFieldValue(state.endpointUrl)
                            showEndpointDialog = true
                        },
                        onSelectAlarmSound = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                when (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO)) {
                                    PackageManager.PERMISSION_GRANTED -> alarmPickerLauncher.launch(arrayOf("audio/*"))
                                    else -> readAudioPermissionLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO)
                                }
                            } else {
                                alarmPickerLauncher.launch(arrayOf("audio/*"))
                            }
                        }
                    )
                }

                if (showEndpointDialog) {
                    AlertDialog(
                        onDismissRequest = { showEndpointDialog = false },
                        title = { Text(text = "Update endpoint") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(text = "Provide a complete HTTPS URL.")
                                OutlinedTextField(
                                    value = endpointField,
                                    onValueChange = { endpointField = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val trimmed = endpointField.text.trim()
                                    if (trimmed.isNotEmpty()) {
                                        ContextCompat.startForegroundService(
                                            context,
                                            Intent(context, PollingForegroundService::class.java).apply {
                                                action = PollingForegroundService.ACTION_UPDATE_ENDPOINT
                                                putExtra(PollingForegroundService.EXTRA_ENDPOINT_URL, trimmed)
                                            }
                                        )
                                        showEndpointDialog = false
                                    }
                                }
                            ) {
                                Text(text = "Save")
                            }
                        },
                        dismissButton = {
                            Button(onClick = { showEndpointDialog = false }) {
                                Text(text = "Cancel")
                            }
                        }
                    )
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)) {
                PackageManager.PERMISSION_GRANTED -> Unit
                else -> notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun MainScreen(
    state: MonitorUiState,
    modifier: Modifier = Modifier,
    onRefresh: () -> Unit,
    onChangeEndpoint: () -> Unit,
    onSelectAlarmSound: () -> Unit
) {
    val formatter = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault()) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StatusCard(state = state, formatter = formatter)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onRefresh, modifier = Modifier.weight(1f)) {
                Text(text = "Refresh Now")
            }
            Button(onClick = onChangeEndpoint, modifier = Modifier.weight(1f)) {
                Text(text = "Change Endpoint")
            }
        }
        Button(onClick = onSelectAlarmSound, modifier = Modifier.fillMaxWidth()) {
            Text(text = "Select Alarm Sound")
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = "Alerts ${if (state.alertActive) "ACTIVE" else "idle"}",
            style = MaterialTheme.typography.bodyLarge,
            color = if (state.alertActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun StatusCard(state: MonitorUiState, formatter: DateTimeFormatter) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = "Endpoint", style = MaterialTheme.typography.labelMedium)
        Text(text = state.endpointUrl, style = MaterialTheme.typography.bodyLarge)
        Text(text = "Last state", style = MaterialTheme.typography.labelMedium)
        Text(
            text = state.lastState?.let { formatState(it) } ?: "Unknown",
            style = MaterialTheme.typography.bodyLarge
        )
        Text(text = "Last updated", style = MaterialTheme.typography.labelMedium)
        Text(
            text = state.lastUpdatedAt?.let { formatter.format(it) } ?: "—",
            style = MaterialTheme.typography.bodyLarge
        )
        Text(text = "Last poll", style = MaterialTheme.typography.labelMedium)
        Text(
            text = state.lastPolledAt?.let { formatter.format(it) } ?: "—",
            style = MaterialTheme.typography.bodyLarge
        )
        Text(text = "Response code", style = MaterialTheme.typography.labelMedium)
        Text(
            text = state.lastResponseCode?.toString() ?: "—",
            style = MaterialTheme.typography.bodyLarge
        )
        state.lastErrorMessage?.let {
            Text(text = "Error", style = MaterialTheme.typography.labelMedium)
            Text(text = it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
        }
        Text(text = "Alarm sound", style = MaterialTheme.typography.labelMedium)
        Text(text = state.alarmSoundUri?.toString() ?: "Default alarm", style = MaterialTheme.typography.bodyLarge)
    }
}

private fun formatState(state: LoginState): String = when (state) {
    LoginState.LOGGED_IN -> "Logged in"
    LoginState.LOGGED_OUT -> "Logged out"
}
