package com.cutroom.studio.core.recording

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class RecordingStatus { IDLE, RECORDING, PAUSED }

data class RecordingUiState(
    val status: RecordingStatus = RecordingStatus.IDLE,
    val elapsedSeconds: Long = 0L,
    val lastSavedLabel: String? = null,
    val lastError: String? = null
)

object RecordingStateManager {
    private val _state = MutableStateFlow(RecordingUiState())
    val state: StateFlow<RecordingUiState> = _state.asStateFlow()

    fun onStarted() {
        _state.update { it.copy(status = RecordingStatus.RECORDING, elapsedSeconds = 0L, lastError = null) }
    }

    fun onPaused() {
        _state.update { it.copy(status = RecordingStatus.PAUSED) }
    }

    fun onResumed() {
        _state.update { it.copy(status = RecordingStatus.RECORDING) }
    }

    fun onTick(seconds: Long) {
        _state.update { it.copy(elapsedSeconds = seconds) }
    }

    fun onStopped(savedLabel: String?) {
        _state.update {
            it.copy(
                status = RecordingStatus.IDLE,
                lastSavedLabel = savedLabel ?: it.lastSavedLabel,
                lastError = null
            )
        }
    }

    fun onError(message: String) {
        _state.update { it.copy(status = RecordingStatus.IDLE, lastError = message) }
    }
}
