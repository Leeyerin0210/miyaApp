package com.nemuria.miya.receiver

import android.content.Intent
import com.nemuria.miya.receiver.BootReceiver.Route
import org.junit.Assert.assertEquals
import org.junit.Test

class BootReceiverRouteTest {

    @Test
    fun `부팅 완료는 알람을 전부 복구한다`() {
        assertEquals(Route.RESTORE_ALL, BootReceiver.routeFor(Intent.ACTION_BOOT_COMPLETED))
    }

    @Test
    fun `앱 업데이트 직후는 방송 알림 동기화만 한다`() {
        assertEquals(Route.SYNC_BROADCAST_ONLY, BootReceiver.routeFor(Intent.ACTION_MY_PACKAGE_REPLACED))
    }

    @Test
    fun `그 밖의 액션과 null은 무시한다`() {
        assertEquals(Route.IGNORE, BootReceiver.routeFor("other"))
        assertEquals(Route.IGNORE, BootReceiver.routeFor(null))
    }
}
