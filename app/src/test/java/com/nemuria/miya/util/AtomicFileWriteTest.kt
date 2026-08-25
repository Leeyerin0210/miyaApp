package com.nemuria.miya.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/**
 * 받다 만 파일이 제자리에 남지 않게 하는 규칙.
 *
 * 목소리·영상은 받아서 암호화한 파일이 있으면 "받아 둔 것"으로 친다. 쓰다 만
 * 파일이 그 자리에 남으면 앱은 다 받은 줄 알고 다시 받지 않는데, 복호화는
 * 실패한다 — 고른 목소리가 영영 기본 알람음으로 울린다.
 */
class AtomicFileWriteTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `다 쓰면 제자리에 놓인다`() {
        val target = File(folder.root, "voice.enc")
        writeAtomically(target) { it.writeText("완성본") }

        assertTrue(target.exists())
        assertEquals("완성본", target.readText())
    }

    @Test
    fun `쓰다 실패하면 제자리에 아무것도 남지 않는다`() {
        val target = File(folder.root, "voice.enc")

        runCatching {
            writeAtomically(target) {
                it.writeText("받다 만 것")
                throw IOException("연결이 끊겼다")
            }
        }

        assertFalse("받다 만 파일이 받아 둔 것으로 보인다", target.exists())
    }

    @Test
    fun `실패해도 이미 받아 둔 파일은 그대로다`() {
        val target = File(folder.root, "voice.enc")
        target.writeText("멀쩡한 옛 파일")

        runCatching {
            writeAtomically(target) {
                it.writeText("받다 만 것")
                throw IOException("연결이 끊겼다")
            }
        }

        assertEquals("멀쩡한 옛 파일", target.readText())
    }

    @Test
    fun `이미 있는 파일은 덮어쓴다`() {
        val target = File(folder.root, "voice.enc")
        target.writeText("옛 파일")

        writeAtomically(target) { it.writeText("새 파일") }

        assertEquals("새 파일", target.readText())
    }

    @Test
    fun `임시 파일을 남기지 않는다`() {
        val target = File(folder.root, "voice.enc")
        writeAtomically(target) { it.writeText("완성본") }
        runCatching { writeAtomically(File(folder.root, "other.enc")) { throw IOException("실패") } }

        val leftovers = folder.root.listFiles()?.map { it.name }?.filterNot { it == "voice.enc" }
        assertEquals(emptyList<String>(), leftovers)
    }

    @Test
    fun `동시에 받아도 제자리에는 완성된 것만 남는다`() {
        // 목록이 두 번 새로 오면 같은 목소리를 두 번 받을 수 있다. 둘이 같은
        // 파일에 겹쳐 쓰면 어느 쪽도 복호화되지 않는 파일이 된다.
        val target = File(folder.root, "voice.enc")
        val threads = (1..8).map { n ->
            Thread { writeAtomically(target) { it.writeText("완성본-$n") } }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }

        assertTrue(target.readText().startsWith("완성본-"))
        assertEquals(listOf("voice.enc"), folder.root.listFiles()?.map { it.name })
    }
}
