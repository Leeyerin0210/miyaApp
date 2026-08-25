package com.nemuria.miya.data.repository

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.util.MediaEncryptionUtil
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

class VoiceRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val encryptionUtil: MediaEncryptionUtil,
    private val firestore: FirebaseFirestore,
    private val storage: FirebaseStorage,
    private val accessibleThemes: AccessibleThemes,
    @ApplicationScope private val appScope: CoroutineScope,
) : VoiceRepository {

    /** 암호화된 보이스 파일이 저장되는 내부 디렉토리 */
    private val voiceDir: File
        get() = File(context.filesDir, "voices").also { it.mkdirs() }

    /**
     * 앱 레벨 캐싱: 읽을 수 있는 테마의 목소리.
     *
     * 예전에는 voices 컬렉션 전체를 구독했지만, 보안 규칙이 숨김 테마의 목소리를
     * 가리면서 그런 쿼리는 통째로 거부된다. 접근 가능한 테마로 좁혀서 묻는다.
     * 개방 목록이 바뀌면 하위 리스너를 다시 붙인다.
     *
     * 구독자가 없으면 5초 후 Firestore 연결 자동 해제.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val accessibleVoicesShared = accessibleThemes.accessibleIds
        .flatMapLatest { themeIds ->
            if (themeIds.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    chunkForWhereIn(themeIds).map { chunk -> voicesForThemes(chunk) },
                ) { chunks -> chunks.toList().flatten() }
            }
        }.shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** whereIn 한도(30개) 안으로 나눠진 테마 묶음 하나를 관찰한다. */
    private fun voicesForThemes(themeIds: List<String>): Flow<List<VoiceAsset>> =
        firestore.collection("voices")
            .whereIn("themeId", themeIds)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.map { doc ->
                    VoiceAsset(
                        id = doc.id,
                        themeId = doc.getString("themeId") ?: "",
                        name = doc.getString("name") ?: "",
                        audioUrl = doc.getString("audioUrl") ?: "",
                        isDownloaded = File(voiceDir, "${doc.id}.enc").exists(),
                    )
                }
            }
            .catch { emit(emptyList()) }

    override fun getAllVoices(): Flow<List<VoiceAsset>> = accessibleVoicesShared

    /**
     * 서버에서 보이스 파일을 다운로드하여 AES-256/GCM으로 암호화 저장.
     * 이미 암호화 파일이 존재하면 스킵.
     *
     * 예전에는 `URL(audioUrl).openStream()`으로 그냥 열었다. 그 요청에는 인증이
     * 붙지 않아 storage.rules가 판정할 수 없었고, 대신 URL에 박힌 다운로드
     * 토큰이 권한을 대신했다 — URL이 새면 누구나 받을 수 있었다는 뜻이다.
     * Storage SDK를 거치면 로그인 토큰이 실려 규칙이 개방 여부를 본다.
     */
    override suspend fun downloadAndStoreVoice(voice: VoiceAsset) = withContext(Dispatchers.IO) {
        val encryptedFile = File(voiceDir, "${voice.id}.enc")
        if (encryptedFile.exists()) return@withContext

        // getReferenceFromUrl은 URL에서 버킷과 경로만 취한다. 문서에 남아 있는
        // 옛 토큰 URL도 그대로 받아들이므로 데이터 이관을 기다릴 필요가 없다.
        storage.getReferenceFromUrl(voice.audioUrl).stream.await().stream.use { inputStream ->
            encryptionUtil.encrypt(inputStream, encryptedFile)
        }
    }

    /**
     * 암호화 파일을 메모리에서 ByteArray로 복호화하여 반환.
     * 디스크에 평문 파일을 절대 생성하지 않음.
     */
    override suspend fun getVoiceBytes(voiceId: String): ByteArray? = withContext(Dispatchers.IO) {
        val encryptedFile = File(voiceDir, "$voiceId.enc")
        if (!encryptedFile.exists()) return@withContext null
        encryptionUtil.decryptToByteArray(encryptedFile) ?: run {
            // 복호화가 안 되는 파일은 고쳐 쓸 수 없다. 그대로 두면 앱이 받아 둔
            // 것으로 보고 다시 받지 않아, 이 목소리는 영영 기본 알람음으로 난다.
            // 지우면 목록이 미다운로드로 보고 다시 받는다 — 원본은 서버에 있다.
            encryptedFile.delete()
            null
        }
    }

    override suspend fun getStoredBytes(): Long = withContext(Dispatchers.IO) {
        voiceDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    override suspend fun clearStoredVoices() = withContext(Dispatchers.IO) {
        // 서버에 원본이 있으니 지워도 잃는 것이 없다. 다음 알람 때 다시 받는다.
        voiceDir.listFiles()?.forEach { it.delete() }
        Unit
    }
}
