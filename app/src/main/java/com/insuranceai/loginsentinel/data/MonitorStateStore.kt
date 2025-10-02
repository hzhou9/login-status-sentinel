package com.insuranceai.loginsentinel.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object MonitorStateStore {
    private val state = MutableStateFlow(MonitorUiState())

    fun state(): StateFlow<MonitorUiState> = state.asStateFlow()

    fun update(transform: (MonitorUiState) -> MonitorUiState) {
        state.update(transform)
    }

    fun current(): MonitorUiState = state.value
}
