package com.nemuria.miya.util

import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * [target]을 다 쓴 뒤에야 제자리에 놓는다.
 *
 * 목소리·영상은 암호화 파일이 **있으면** 받아 둔 것으로 친다. 그래서 받는
 * 도중에 끊긴 파일이 그 자리에 남으면 최악이다 — 앱은 다 받은 줄 알고 다시
 * 받지 않는데, 복호화는 실패해서 고른 목소리 대신 기본 알람음이 난다. 유저가
 * 할 수 있는 일은 설정에서 저장 공간을 통째로 비우는 것뿐이고, 그마저도 무엇이
 * 잘못됐는지 알 수 없다.
 *
 * 그래서 임시 파일에 먼저 쓰고, 끝난 것만 옮긴다. 실패하면 임시 파일만 지우고
 * 제자리는 건드리지 않는다 — 이미 멀쩡한 파일이 있었다면 그대로 남는다.
 *
 * 임시 이름을 매번 다르게 잡는 이유는 같은 파일을 동시에 받는 경우 때문이다.
 * 목록이 두 번 새로 오면 같은 목소리를 두 번 받을 수 있는데, 둘이 같은 자리에
 * 겹쳐 쓰면 어느 쪽으로도 복호화되지 않는 파일이 된다. 각자 제 임시 파일에 쓰고
 * 나중에 끝난 쪽이 제자리를 차지하면, 남는 것은 언제나 완성된 파일이다.
 */
internal fun <T> writeAtomically(target: File, write: (File) -> T): T {
    val temp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.part")
    try {
        val result = write(temp)
        moveIntoPlace(temp, target)
        return result
    } finally {
        // 옮겨졌으면 이미 없다. 실패했으면 여기서 치운다.
        temp.delete()
    }
}

/**
 * 리눅스(안드로이드)에서는 rename이 있는 파일을 그대로 덮어쓴다. 개발 기기의
 * JVM 등 그렇지 않은 환경을 위해 한 번 지우고 다시 시도한다.
 */
private fun moveIntoPlace(temp: File, target: File) {
    if (temp.renameTo(target)) return
    target.delete()
    if (!temp.renameTo(target)) {
        throw IOException("파일을 제자리에 놓지 못했습니다: ${target.name}")
    }
}
