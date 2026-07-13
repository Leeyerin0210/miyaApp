package com.nemuria.miya.data.repository

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.util.VoiceEncryptionUtil
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import javax.inject.Inject

class VoiceRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val encryptionUtil: VoiceEncryptionUtil,
    private val firestore: FirebaseFirestore,
    @ApplicationScope private val appScope: CoroutineScope,
) : VoiceRepository {

    /** 암호화된 보이스 파일이 저장되는 내부 디렉토리 */
    private val voiceDir: File
        get() = File(context.filesDir, "voices").also { it.mkdirs() }

    /**
     * 앱 레벨 캐싱: voices 컬렉션 전체 (구매 여부 제외).
     * 구독자가 없으면 5초 후 Firestore 연결 자동 해제.
     */
    private val allVoicesShared = firestore.collection("voices")
        .snapshots()
        .map { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                VoiceAsset(
                    id = doc.id,
                    themeId = doc.getString("themeId") ?: "",
                    name = doc.getString("name") ?: "",
                    audioUrl = doc.getString("audioUrl") ?: "",
                    isDownloaded = File(voiceDir, "${doc.id}.enc").exists()
                )
            }
        }.shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    override fun getAllVoices(): Flow<List<VoiceAsset>> = allVoicesShared

    override fun getVoicesByTheme(themeId: String): Flow<List<VoiceAsset>> =
        allVoicesShared.map { voices ->
            voices
                .filter { it.themeId == themeId }
                .map { it.copy(isDownloaded = File(voiceDir, "${it.id}.enc").exists()) }
        }

    /**
     * 서버에서 보이스 파일을 다운로드하여 AES-256/GCM으로 암호화 저장.
     * 이미 암호화 파일이 존재하면 스킵.
     */
    override suspend fun downloadAndStoreVoice(voice: VoiceAsset) = withContext(Dispatchers.IO) {
        val encryptedFile = File(voiceDir, "${voice.id}.enc")
        if (encryptedFile.exists()) return@withContext

        URL(voice.audioUrl).openStream().use { inputStream ->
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
        encryptionUtil.decryptToByteArray(encryptedFile)
    }
}
