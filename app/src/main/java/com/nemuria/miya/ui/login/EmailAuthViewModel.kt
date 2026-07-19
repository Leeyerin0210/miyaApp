package com.nemuria.miya.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface EmailAuthState {
    object Idle : EmailAuthState
    object Loading : EmailAuthState
    object Success : EmailAuthState
    object PasswordResetSent : EmailAuthState
    data class Error(val message: String) : EmailAuthState
}

@HiltViewModel
class EmailAuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<EmailAuthState>(EmailAuthState.Idle)
    val uiState: StateFlow<EmailAuthState> = _uiState.asStateFlow()

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = EmailAuthState.Loading
            authRepository.signInWithEmail(email, password)
                .onSuccess { _uiState.value = EmailAuthState.Success }
                .onFailure { _uiState.value = EmailAuthState.Error(it.message ?: "Unknown error occurred") }
        }
    }

    fun signUp(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = EmailAuthState.Loading
            authRepository.signUpWithEmail(email, password)
                .onSuccess { _uiState.value = EmailAuthState.Success }
                .onFailure { _uiState.value = EmailAuthState.Error(it.message ?: "Unknown error occurred") }
        }
    }

    fun sendPasswordReset(email: String) {
        viewModelScope.launch {
            _uiState.value = EmailAuthState.Loading
            authRepository.sendPasswordResetEmail(email)
                .onSuccess { _uiState.value = EmailAuthState.PasswordResetSent }
                .onFailure { _uiState.value = EmailAuthState.Error(it.message ?: "Unknown error occurred") }
        }
    }

    /** 로그인/회원가입/비밀번호 재설정 모드를 전환할 때 이전 모드의 잔여 Error/Loading 상태를 지운다. */
    fun resetState() {
        _uiState.value = EmailAuthState.Idle
    }
}
