package com.insuranceai.loginsentinel.data

import android.net.Uri
import java.time.Instant

data class MonitorUiState(
    val endpointUrl: String = PreferencesManager.DEFAULT_ENDPOINT,
    val lastState: LoginState? = null,
    val lastUpdatedAt: Instant? = null,
    val lastPolledAt: Instant? = null,
    val lastResponseCode: Int? = null,
    val lastErrorMessage: String? = null,
    val alertActive: Boolean = false,
    val notifyType: Int? = null,
    val alarmSoundUri: Uri? = null
)

enum class LoginState {
    LOGGED_IN,
    LOGGED_OUT
}
