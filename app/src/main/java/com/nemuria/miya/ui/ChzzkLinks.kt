package com.nemuria.miya.ui

import android.content.Context
import android.content.Intent
import android.net.Uri

object ChzzkLinks {
    const val CHANNEL_ID = "0954dd30ea5bb7e75a551b876f9de917"
    const val CHANNEL_URL = "https://chzzk.naver.com/live/$CHANNEL_ID"
}

/** 미야 채널 방송을 연다. 치지직 앱이 이 https 주소를 맡고 있으면 앱으로, 아니면 브라우저로 열린다. */
fun Context.openChzzkChannel() {
    runCatching { startActivity(chzzkChannelIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun chzzkChannelIntent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse(ChzzkLinks.CHANNEL_URL))
