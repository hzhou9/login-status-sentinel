package com.insuranceai.loginsentinel.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.insuranceai.loginsentinel.R
import com.insuranceai.loginsentinel.alert.AlertActivity
import com.insuranceai.loginsentinel.alert.AlertManager
import com.insuranceai.loginsentinel.data.FetchResult
import com.insuranceai.loginsentinel.data.LoginState
import com.insuranceai.loginsentinel.data.LoginStatusRepository
import com.insuranceai.loginsentinel.data.MonitorStateStore
import com.insuranceai.loginsentinel.data.PreferencesManager
import com.insuranceai.loginsentinel.ui.MainActivity
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class PollingForegroundService : LifecycleService() {

    private val preferences by lazy { PreferencesManager(this) }
    private val repository = LoginStatusRepository()
    private val alertManager by lazy { AlertManager(this) }
    private val commandChannel = Channel<ServiceCommand>(Channel.UNLIMITED)
    private val forcePollChannel = Channel<Unit>(Channel.CONFLATED)
    private val pollMutex = Mutex()

    private val statusFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        .withZone(ZoneId.systemDefault())

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        startForeground(STATUS_NOTIFICATION_ID, buildStatusNotification("Starting monitor"))

        lifecycleScope.launch {
            var backoffMillis = POLL_INTERVAL_MILLIS
            while (isActive) {
                val success = performPoll()
                backoffMillis = if (success) {
                    POLL_INTERVAL_MILLIS
                } else {
                    (backoffMillis * 2).coerceAtMost(MAX_BACKOFF_MILLIS)
                }

                val waitMillis = if (success) POLL_INTERVAL_MILLIS else backoffMillis

                if (forcePollChannel.tryReceive().isSuccess) {
                    continue
                }

                val forced = withTimeoutOrNull(waitMillis) {
                    forcePollChannel.receiveCatching().getOrNull()
                } != null

                if (forced) {
                    continue
                }
            }
        }

        lifecycleScope.launch {
            for (command in commandChannel) {
                when (command) {
                    ServiceCommand.ForcePoll -> forcePollChannel.trySend(Unit)
                    ServiceCommand.AcknowledgeAlert -> stopAlertWorkflow()
                    is ServiceCommand.UpdateEndpoint -> {
                        preferences.setEndpointUrl(command.url)
                        MonitorStateStore.update { it.copy(endpointUrl = command.url) }
                        forcePollChannel.trySend(Unit)
                    }
                    is ServiceCommand.UpdateAlarmSound -> {
                        val uri = command.uri
                        preferences.setAlarmSoundUri(uri)
                        MonitorStateStore.update { it.copy(alarmSoundUri = uri) }
                        if (MonitorStateStore.current().alertActive) {
                            // Restart alert with new tone
                            stopAlertWorkflow()
                            startAlertWorkflow()
                        }
                    }
                }
            }
        }

        MonitorStateStore.update {
            it.copy(
                endpointUrl = preferences.getEndpointUrl(),
                alarmSoundUri = preferences.getAlarmSoundUri()
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_FORCE_POLL -> commandChannel.trySend(ServiceCommand.ForcePoll)
            ACTION_ACKNOWLEDGE_ALERT -> commandChannel.trySend(ServiceCommand.AcknowledgeAlert)
            ACTION_UPDATE_ENDPOINT -> {
                val url = intent.getStringExtra(EXTRA_ENDPOINT_URL)?.takeIf { it.isNotBlank() }
                if (url != null) {
                    commandChannel.trySend(ServiceCommand.UpdateEndpoint(url))
                }
            }
            ACTION_UPDATE_ALARM -> {
                val uriString = intent.getStringExtra(EXTRA_ALARM_URI)
                commandChannel.trySend(ServiceCommand.UpdateAlarmSound(uriString?.let(Uri::parse)))
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        commandChannel.close()
        forcePollChannel.close()
    }

    private suspend fun performPoll(): Boolean {
        return pollMutex.withLock {
            val endpoint = MonitorStateStore.current().endpointUrl.ifBlank { PreferencesManager.DEFAULT_ENDPOINT }
            when (val result = repository.fetch(endpoint)) {
                is FetchResult.Success -> {
                    handleSuccess(result, Instant.now())
                    true
                }
                is FetchResult.Failure -> {
                    handleFailure(result, Instant.now())
                    false
                }
            }
        }
    }

    private fun handleSuccess(result: FetchResult.Success, polledAt: Instant) {
        val snapshot = result.snapshot
        MonitorStateStore.update {
            it.copy(
                lastState = snapshot.state,
                lastUpdatedAt = snapshot.updatedAt,
                lastPolledAt = polledAt,
                lastResponseCode = snapshot.statusCode,
                lastErrorMessage = null,
                notifyType = snapshot.notifyType
            )
        }

        if (snapshot.state == LoginState.LOGGED_OUT) {
            startAlertWorkflow()
        } else {
            stopAlertWorkflow()
        }

        val body = getString(
            R.string.notification_body_ok,
            formatDisplayState(snapshot.state),
            statusFormatter.format(snapshot.updatedAt)
        )
        updateStatusNotification(body)
    }

    private fun handleFailure(result: FetchResult.Failure, polledAt: Instant) {
        MonitorStateStore.update {
            it.copy(
                lastState = LoginState.LOGGED_OUT,
                lastUpdatedAt = null,
                lastPolledAt = polledAt,
                lastResponseCode = result.statusCode,
                lastErrorMessage = result.message
            )
        }
        startAlertWorkflow()
        updateStatusNotification(getString(R.string.notification_body_alert))
    }

    private fun startAlertWorkflow() {
        val currentState = MonitorStateStore.current()
        alertManager.startAlert(currentState.alarmSoundUri)
        if (!currentState.alertActive) {
            MonitorStateStore.update { it.copy(alertActive = true) }
            launchAlertScreen()
        }
        showAlertNotification()
    }

    private fun stopAlertWorkflow() {
        alertManager.stopAlert()
        dismissAlertNotification()
        if (MonitorStateStore.current().alertActive) {
            MonitorStateStore.update { it.copy(alertActive = false) }
        }
        updateStatusNotification(
            MonitorStateStore.current().lastUpdatedAt?.let {
                getString(
                    R.string.notification_body_ok,
                    formatDisplayState(MonitorStateStore.current().lastState),
                    statusFormatter.format(it)
                )
            } ?: getString(R.string.notification_title_monitoring)
        )
    }

    private fun launchAlertScreen() {
        val alertIntent = Intent(this, AlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        ContextCompat.startActivity(this, alertIntent, null)
    }

    private fun showAlertNotification() {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, AlertActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag()
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_app_icon)
            .setContentTitle(getString(R.string.notification_title_monitoring))
            .setContentText(getString(R.string.notification_body_alert))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(false)
            .setOngoing(true)
            .setFullScreenIntent(pendingIntent, true)

        NotificationManagerCompat.from(this).notify(ALERT_NOTIFICATION_ID, builder.build())
    }

    private fun dismissAlertNotification() {
        NotificationManagerCompat.from(this).cancel(ALERT_NOTIFICATION_ID)
    }

    private fun updateStatusNotification(contentText: String) {
        val notification = buildStatusNotification(contentText)
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(STATUS_NOTIFICATION_ID, notification)
    }

    private fun buildStatusNotification(contentText: String): Notification {
        val mainIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag()
        )

        return NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_app_icon)
            .setContentTitle(getString(R.string.notification_title_monitoring))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(mainIntent)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val statusChannel = NotificationChannel(
                CHANNEL_STATUS,
                getString(R.string.notification_channel_status),
                NotificationManager.IMPORTANCE_LOW
            )

            val alertChannel = NotificationChannel(
                CHANNEL_ALERT,
                getString(R.string.notification_channel_alert),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(statusChannel)
            manager?.createNotificationChannel(alertChannel)
        }
    }

    private fun mutableFlag(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PendingIntent.FLAG_IMMUTABLE
    } else {
        0
    }

    private fun formatDisplayState(state: LoginState?): String = when (state) {
        LoginState.LOGGED_IN -> "Logged in"
        LoginState.LOGGED_OUT -> "Logged out"
        null -> "Unknown"
    }

    sealed interface ServiceCommand {
        data object ForcePoll : ServiceCommand
        data object AcknowledgeAlert : ServiceCommand
        data class UpdateEndpoint(val url: String) : ServiceCommand
        data class UpdateAlarmSound(val uri: Uri?) : ServiceCommand
    }

    companion object {
        private const val POLL_INTERVAL_MILLIS = 60_000L
        private const val MAX_BACKOFF_MILLIS = 5 * 60_000L
        private const val STATUS_NOTIFICATION_ID = 1001
        private const val ALERT_NOTIFICATION_ID = 1002
        private const val CHANNEL_STATUS = "status_channel"
        private const val CHANNEL_ALERT = "alert_channel"

        const val ACTION_FORCE_POLL = "com.insuranceai.loginsentinel.action.FORCE_POLL"
        const val ACTION_ACKNOWLEDGE_ALERT = "com.insuranceai.loginsentinel.action.ACK_ALERT"
        const val ACTION_UPDATE_ENDPOINT = "com.insuranceai.loginsentinel.action.UPDATE_ENDPOINT"
        const val ACTION_UPDATE_ALARM = "com.insuranceai.loginsentinel.action.UPDATE_ALARM"

        const val EXTRA_ENDPOINT_URL = "extra_endpoint_url"
        const val EXTRA_ALARM_URI = "extra_alarm_uri"

        fun buildStartIntent(context: Context): Intent = Intent(context, PollingForegroundService::class.java)
    }
}
