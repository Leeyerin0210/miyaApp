package com.nemuria.miya.data.repository

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.nemuria.miya.BuildConfig
import com.nemuria.miya.domain.model.AppUpdateInfo
import com.nemuria.miya.receiver.AppUpdateInstallReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 앱 안에서 새 버전을 받아 설치한다.
 *
 * 흐름: [latest]로 서버 버전을 보고 → [download]로 APK를 받아 해시·패키지를 확인하고
 * → [install]로 안드로이드 설치 화면을 연다. 설치 결과는
 * [AppUpdateInstallReceiver.status]로 돌아온다.
 *
 * 서명은 따로 보지 않는다. 설치된 앱과 서명이 다르면 안드로이드가 설치를 거절하고,
 * 그 실패도 같은 경로로 돌아온다.
 */
@Singleton
class AppUpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firestore: FirebaseFirestore,
    private val storage: FirebaseStorage,
    private val session: FirebaseSession,
) {
    private val updateDir: File
        get() = File(context.cacheDir, "updates").also { it.mkdirs() }

    fun latest(): Flow<AppUpdateInfo?> =
        session.after { firestore.collection("appConfig").document("latestRelease").snapshots() }
            .map { doc ->
                if (!doc.exists()) return@map null
                AppUpdateInfo(
                    versionCode = (doc.getLong("versionCode") ?: return@map null).toInt(),
                    versionName = doc.getString("versionName") ?: "",
                    apkUrl = doc.getString("apkUrl") ?: "",
                    sha256 = doc.getString("sha256")?.lowercase() ?: "",
                    notes = doc.getString("notes") ?: "",
                    required = doc.getBoolean("required") ?: false,
                )
            }
            // 규칙이 막거나 연결이 끊기면 업데이트를 묻지 않는다. 앱 사용을 막을 일이 아니다.
            .catch { emit(null) }

    /** 이 기기에서 미야가 APK를 설치해도 되는지. 처음에는 유저가 설정에서 허용해야 한다. */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * APK를 받아 확인한다. 실패하면 이유를 담은 예외를 던진다.
     *
     * 확인하는 것: 올린 파일과 해시가 같은가, 미야의 APK인가, 문서가 말하는 버전인가.
     * 버전을 대조하는 이유는 어드민에서 versionCode를 잘못 적었을 때 같은 버전을
     * 끝없이 다시 받게 되는 것을 막기 위해서다.
     */
    suspend fun download(info: AppUpdateInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        updateDir.listFiles()?.forEach { it.delete() }
        val apk = File(updateDir, "miya-${info.versionCode}.apk")
        session.await()
        storage.getReferenceFromUrl(info.apkUrl).getFile(apk)
            .addOnProgressListener { snap ->
                if (snap.totalByteCount > 0) onProgress(snap.bytesTransferred.toFloat() / snap.totalByteCount)
            }
            .await()

        if (sha256Of(apk) != info.sha256) {
            apk.delete()
            error("받은 파일이 올린 파일과 다릅니다")
        }
        val archive = context.packageManager.getPackageArchiveInfo(apk.path, 0)
        if (archive?.packageName != context.packageName) {
            apk.delete()
            error("미야 앱 파일이 아닙니다")
        }
        @Suppress("DEPRECATION")
        val archiveVersion = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode.toInt() else archive.versionCode
        if (archiveVersion != info.versionCode) {
            apk.delete()
            error("파일 버전(${archiveVersion})이 안내된 버전(${info.versionCode})과 다릅니다")
        }
        apk
    }

    /**
     * 설치를 시작한다. 안드로이드가 확인 화면을 띄우거나(대부분), 미야가 직접 설치한
     * 앱이면 Android 12부터는 확인 없이 설치할 수도 있다. 결과는 리시버로 온다.
     */
    suspend fun install(apk: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("miya.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, AppUpdateInstallReceiver::class.java)
            // 설치기가 결과를 extra로 채워 보내므로 MUTABLE이어야 한다.
            val pending = PendingIntent.getBroadcast(
                context,
                sessionId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(pending.intentSender)
        }
    }

    /** 앱을 켤 때 부른다. 이미 설치가 끝난 업데이트 파일을 지운다. */
    fun clearDownloads() {
        updateDir.listFiles()?.forEach { it.delete() }
    }

    /** 지금 깔린 앱의 versionCode. */
    val installedVersionCode: Int get() = BuildConfig.VERSION_CODE

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
