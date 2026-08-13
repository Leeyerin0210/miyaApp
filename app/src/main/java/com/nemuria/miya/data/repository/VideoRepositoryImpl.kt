package com.nemuria.miya.data.repository

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.VideoAlarmLimits
import com.nemuria.miya.domain.model.VideoAsset
import com.nemuria.miya.domain.model.VideoPlayback
import com.nemuria.miya.domain.model.formatPlaybackMeta
import com.nemuria.miya.domain.model.parsePlaybackMeta
import com.nemuria.miya.domain.repository.VideoRepository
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
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * 알람 영상의 다운로드·암호화 보관·복호화를 담당한다.
 *
 * 목소리([VoiceRepositoryImpl])와 같은 파이프라인이며 디렉토리만 다르다.
 * 평문 영상은 디스크에 만들지 않는다.
 */
class VideoRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val encryptionUtil: MediaEncryptionUtil,
    private val firestore: FirebaseFirestore,
    private val storage: FirebaseStorage,
    private val accessibleThemes: AccessibleThemes,
    @ApplicationScope private val appScope: CoroutineScope,
) : VideoRepository {

    /** 암호화된 영상 파일이 저장되는 내부 디렉토리 */
    private val videoDir: File
        get() = File(context.filesDir, "videos").also { it.mkdirs() }

    /** 초점을 적어 두는 파일. `.enc`와 수명이 같다 — 함께 쓰고 함께 지운다. */
    private fun metaFile(videoId: String) = File(videoDir, "$videoId.meta")

    /** 초점을 파일 옆에 적어 둔다. 실패해도 재생을 막지 않는다 — 가운데로 떨어질 뿐이다. */
    private fun writeMeta(video: VideoAsset) {
        runCatching {
            metaFile(video.id).writeText(
                formatPlaybackMeta(VideoPlayback(video.focusX, video.focusY)),
            )
        }
    }

    /**
     * 읽을 수 있는 테마의 영상.
     *
     * 목소리와 같은 이유로 컬렉션 전체 구독을 쓸 수 없다. 보안 규칙이 숨김
     * 테마의 영상을 가리기 때문에 접근 가능한 테마로 좁혀서 묻는다.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val accessibleVideosShared = accessibleThemes.accessibleIds
        .flatMapLatest { themeIds ->
            if (themeIds.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    chunkForWhereIn(themeIds).map { chunk -> videosForThemes(chunk) },
                ) { chunks -> chunks.toList().flatten() }
            }
        }.onEach { videos ->
            // 미야가 초점을 고쳐도 이미 받아 둔 기기에는 옛 값이 남는다. 목록을
            // 보는 김에 맞춰 둔다 — 이미 도는 구독이라 조회가 늘지 않는다.
            withContext(Dispatchers.IO) {
                videos.filter { it.isDownloaded }.forEach { writeMeta(it) }
            }
        }.shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** whereIn 한도(30개) 안으로 나눠진 테마 묶음 하나를 관찰한다. */
    private fun videosForThemes(themeIds: List<String>): Flow<List<VideoAsset>> =
        firestore.collection("videos")
            .whereIn("themeId", themeIds)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.map { doc ->
                    VideoAsset(
                        id = doc.id,
                        themeId = doc.getString("themeId") ?: "",
                        name = doc.getString("name") ?: "",
                        videoUrl = doc.getString("videoUrl") ?: "",
                        durationSec = (doc.getLong("durationSec") ?: 0L).toInt(),
                        focusX = (doc.getDouble("focusX") ?: 0.5).toFloat(),
                        focusY = (doc.getDouble("focusY") ?: 0.5).toFloat(),
                        isDownloaded = File(videoDir, "${doc.id}.enc").exists(),
                    )
                }
            }
            .catch { emit(emptyList()) }

    override fun getAllVideos(): Flow<List<VideoAsset>> = accessibleVideosShared

    override fun getThemeVideos(themeId: String): Flow<List<VideoAsset>> =
        accessibleVideosShared.map { videos -> videos.filter { it.themeId == themeId } }

    override fun isDownloaded(videoId: String): Boolean =
        File(videoDir, "$videoId.enc").exists()

    /**
     * 영상을 받아 AES-256/GCM으로 암호화 저장한다.
     *
     * 알람이 울리는 순간이 아니라 알람을 저장하는 시점에 호출해야 한다.
     * 울릴 때 20MB를 받게 두면 네트워크가 없거나 느릴 때 알람이 실패한다.
     */
    override suspend fun downloadAndStoreVideo(video: VideoAsset): Result<Unit> =
        withContext(Dispatchers.IO) {
            val encryptedFile = File(videoDir, "${video.id}.enc")
            if (encryptedFile.exists()) {
                // 파일은 그대로여도 초점은 그사이 바뀌었을 수 있다.
                writeMeta(video)
                return@withContext Result.success(Unit)
            }

            if (!VideoAlarmLimits.isDurationAllowed(video.durationSec)) {
                return@withContext Result.failure(
                    IllegalArgumentException(
                        "영상은 ${VideoAlarmLimits.MAX_DURATION_SEC}초를 넘을 수 없습니다.",
                    ),
                )
            }

            try {
                // 생 URL을 여는 대신 Storage SDK를 거친다. 요청에 로그인 토큰이
                // 실려야 storage.rules가 개방 여부를 보고 판정할 수 있다.
                // 자세한 사정은 VoiceRepositoryImpl.downloadAndStoreVoice 참고.
                storage.getReferenceFromUrl(video.videoUrl).stream.await().stream.use { input ->
                    encryptionUtil.encrypt(input, encryptedFile)
                }
                // 다운로드가 끝나야 실제 크기를 알 수 있다. 상한을 넘으면 남기지 않는다.
                if (!VideoAlarmLimits.isSizeAllowed(encryptedFile.length())) {
                    encryptedFile.delete()
                    metaFile(video.id).delete()
                    return@withContext Result.failure(
                        IllegalArgumentException("영상이 너무 큽니다 (최대 20MB)."),
                    )
                }
                writeMeta(video)
                Result.success(Unit)
            } catch (e: Exception) {
                encryptedFile.delete()
                metaFile(video.id).delete()
                Result.failure(e)
            }
        }

    /**
     * 암호화 파일을 메모리에서 ByteArray로 복호화한다.
     * 상한을 넘거나 파일이 없으면 null — 호출자는 알람음으로 폴백해야 한다.
     */
    override suspend fun getVideoBytes(videoId: String): ByteArray? = withContext(Dispatchers.IO) {
        val encryptedFile = File(videoDir, "$videoId.enc")
        if (!encryptedFile.exists()) return@withContext null
        if (!VideoAlarmLimits.isSizeAllowed(encryptedFile.length())) return@withContext null
        runCatching { encryptionUtil.decryptToByteArray(encryptedFile) }.getOrNull()
    }

    override suspend fun getVideoPlayback(videoId: String): VideoPlayback =
        withContext(Dispatchers.IO) {
            parsePlaybackMeta(runCatching { metaFile(videoId).readText() }.getOrNull())
        }
}
