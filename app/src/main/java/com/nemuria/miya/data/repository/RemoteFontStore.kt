package com.nemuria.miya.data.repository

import android.content.Context
import android.graphics.Typeface
import com.google.firebase.storage.FirebaseStorage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버에 올린 테마 글꼴을 받아 기기에 둔다.
 *
 * 파일 이름은 URL에서 나온다. 어드민은 파일을 바꿀 때마다 URL의 `v`를 새로 박으므로
 * (admin/src/storageUrl.ts) 같은 경로에 덮어써도 새 파일로 받는다.
 *
 * 목소리처럼 암호화하지 않는다. 글꼴은 감출 대상이 아니고, 화면을 그릴 때마다
 * 읽혀야 해서 복호화 비용을 매번 치를 이유가 없다.
 */
@Singleton
class RemoteFontStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val storage: FirebaseStorage,
    private val session: FirebaseSession,
) {
    private val fontDir: File
        get() = File(context.filesDir, "fonts").also { it.mkdirs() }

    /** 이미 받아 둔 파일. 네트워크를 보지 않으므로 앱을 켜자마자 불러도 된다. */
    fun cachedFile(url: String): File? = fileFor(url).takeIf { it.exists() }

    /**
     * 받아 둔 파일을 돌려주고, 없으면 받는다. 받지 못했거나 글꼴로 읽히지 않으면 null.
     *
     * 반쯤 받은 파일이 글꼴 자리에 놓이면 글자를 그리다 앱이 죽는다. 그래서 임시
     * 파일로 받고, 글꼴로 열리는지 확인한 뒤에야 제 이름으로 옮긴다.
     */
    suspend fun fetch(url: String): File? = withContext(Dispatchers.IO) {
        cachedFile(url)?.let { return@withContext it }
        val target = fileFor(url)
        val part = File(fontDir, "${target.name}.part")
        runCatching {
            session.await()
            storage.getReferenceFromUrl(url).getFile(part).await()
            check(Typeface.Builder(part).build() != null) { "글꼴로 읽히지 않는 파일" }
            check(part.renameTo(target)) { "이름을 바꾸지 못함" }
            target
        }.getOrElse {
            part.delete()
            null
        }
    }

    /** [urls] 말고는 지운다. 테마를 바꿀 때마다 글꼴이 쌓이지 않게 한다. */
    fun keepOnly(urls: Collection<String>) {
        val keep = urls.map { fileFor(it).name }.toSet()
        fontDir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
    }

    private fun fileFor(url: String): File {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(32)
        return File(fontDir, "$hash.font")
    }
}
