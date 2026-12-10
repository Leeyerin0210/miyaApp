package com.nemuria.miya.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.nemuria.miya.BuildConfig

object ChzzkLinks {
    const val CHANNEL_ID = "0954dd30ea5bb7e75a551b876f9de917"
    const val CHANNEL_URL = "https://chzzk.naver.com/live/$CHANNEL_ID"

    /** 팬 로그인용 치지직 클라이언트 id. 빌드할 때 넣지 않았으면 비어 있고, 로그인 버튼이 꺼진다. */
    const val FAN_CLIENT_ID: String = BuildConfig.CHZZK_FAN_CLIENT_ID

    /** 치지직이 인증 코드를 돌려보내는 서버 함수. 치지직 개발자 센터에 등록한 값과 같아야 한다. */
    const val AUTH_REDIRECT_URI = "https://asia-northeast3-miya-app-42753.cloudfunctions.net/chzzkAuthCallback"
}

/** 미야 채널 방송을 연다. 치지직 앱이 이 https 주소를 맡고 있으면 앱으로, 아니면 브라우저로 열린다. */
fun Context.openChzzkChannel() {
    runCatching { startActivity(chzzkChannelIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun chzzkChannelIntent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse(ChzzkLinks.CHANNEL_URL))
