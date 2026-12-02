package com.nemuria.miya.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 앱 업데이트 설치 결과를 받는다.
 *
 * 설치기는 대개 "유저 확인이 필요하다"를 먼저 보내온다. 그때 함께 온 확인 화면을
 * 띄운다. 설치가 성공하면 앱이 새 버전으로 다시 시작되므로 성공은 따로 다룰 것이 없다.
 */
class AppUpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm == null) {
                    _status.value = InstallStatus.Failed("설치 화면을 열지 못했어요")
                    return
                }
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> _status.value = InstallStatus.Succeeded
            // 유저가 설치 화면에서 취소했다. 실패라고 알리지 않고 다시 고를 수 있게 둔다.
            PackageInstaller.STATUS_FAILURE_ABORTED -> _status.value = InstallStatus.Cancelled
            else -> _status.value = InstallStatus.Failed(failureMessage(status))
        }
    }

    private fun failureMessage(status: Int): String = when (status) {
        PackageInstaller.STATUS_FAILURE_CONFLICT,
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
        -> "지금 앱과 서명이 달라 설치할 수 없어요"
        PackageInstaller.STATUS_FAILURE_STORAGE -> "저장 공간이 부족해요"
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "기기 설정이 설치를 막았어요"
        else -> "설치하지 못했어요"
    }

    sealed interface InstallStatus {
        data object Idle : InstallStatus
        data object Cancelled : InstallStatus
        data object Succeeded : InstallStatus
        data class Failed(val message: String) : InstallStatus
    }

    companion object {
        // 리시버는 매번 새로 만들어지므로 결과는 프로세스 단위로 들고 있는다.
        private val _status = MutableStateFlow<InstallStatus>(InstallStatus.Idle)
        val status: StateFlow<InstallStatus> = _status.asStateFlow()

        fun reset() {
            _status.value = InstallStatus.Idle
        }
    }
}
