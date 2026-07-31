package com.nemuria.miya.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountInfo(
    val email: String = "",
    val displayName: String = "",
    /** 구글 로그인인지 이메일 로그인인지. 비밀번호 변경을 보여줄지 판단한다. */
    val isGoogleAccount: Boolean = false,
    val signedIn: Boolean = false,
)

@HiltViewModel
class AccountViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    val account: StateFlow<AccountInfo> = authRepository.currentUser
        .map { user ->
            if (user == null) {
                AccountInfo()
            } else {
                AccountInfo(
                    email = user.email.orEmpty(),
                    displayName = user.displayName.orEmpty(),
                    isGoogleAccount = user.providerData.any { it.providerId == "google.com" },
                    signedIn = true,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccountInfo())

    /** 화면에 그대로 띄우는 안내/오류 문구. 한 번 보여주고 [consumeMessage]로 지운다. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _accountDeleted = MutableStateFlow(false)
    val accountDeleted: StateFlow<Boolean> = _accountDeleted.asStateFlow()

    fun consumeMessage() { _message.value = null }

    fun sendPasswordResetEmail() {
        val email = account.value.email
        if (email.isBlank()) {
            _message.value = "이메일 주소가 없어 재설정 메일을 보낼 수 없습니다."
            return
        }
        viewModelScope.launch {
            authRepository.sendPasswordResetEmail(email)
                .onSuccess { _message.value = "$email 으로 재설정 메일을 보냈어요." }
                .onFailure { _message.value = it.message ?: "메일을 보내지 못했습니다." }
        }
    }

    fun signOut(onSignedOut: () -> Unit) {
        viewModelScope.launch {
            authRepository.signOut()
            onSignedOut()
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            authRepository.deleteAccount()
                .onSuccess {
                    _accountDeleted.value = true
                    onDeleted()
                }
                .onFailure { _message.value = it.message ?: "계정을 삭제하지 못했습니다." }
        }
    }
}
