package com.insuranceai.loginsentinel

import android.app.Application
import com.insuranceai.loginsentinel.data.MonitorStateStore
import com.insuranceai.loginsentinel.data.PreferencesManager

class LoginSentinelApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val preferences = PreferencesManager(this)
        MonitorStateStore.update {
            it.copy(
                endpointUrl = preferences.getEndpointUrl(),
                alarmSoundUri = preferences.getAlarmSoundUri()
            )
        }
    }
}
