package com.nemuria.miya.domain.model

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** 치지직 로그인 콜백 딥링크(`miya://auth`)를 읽은 결과. */
sealed interface LoginCallback {
    /** 서버가 일회용 티켓을 줬다. [state]가 보낸 값과 같아야 쓴다. */
    data class Ticket(val ticket: String, val state: String) : LoginCallback

    /** 로그인이 실패했다. 형식이 틀린 티켓도 여기로 온다. */
    data class Failed(val state: String?) : LoginCallback

    /** 우리 로그인 콜백이 아니다. */
    data object NotOurs : LoginCallback
}

/** 돌아온 콜백을 어떻게 할지. state가 우리가 보낸 값과 같을 때만 우리 로그인이다. */
sealed interface CallbackDecision {
    /** 우리 로그인이 티켓을 받았다. 저장한 verifier로 바꾼다. */
    data class Redeem(val ticket: String) : CallbackDecision

    /** 우리 로그인이 실패로 돌아왔다. */
    data object FailOurs : CallbackDecision

    /** 우리가 시작하지 않은 콜백이다. 저장한 값을 건드리지 않고 버린다. */
    data object Ignore : CallbackDecision
}

/**
 * 한 번의 로그인 시도에 묶는 값들.
 *
 * [verifier]는 기기에만 두고, 치지직에는 그 해시인 [challenge]만 [state]에 실어 보낸다.
 * 서버는 티켓을 바꿔 줄 때 verifier를 받아 challenge와 맞춰 본다. 그래서 딥링크를
 * 가로챈 다른 앱이 티켓을 얻어도 verifier 없이는 로그인하지 못한다.
 */
data class Pkce(val nonce: String, val verifier: String, val challenge: String) {
    /** 치지직에 보내는 state. 서버는 마지막 "." 뒤를 challenge로 읽는다. */
    val state: String get() = "$nonce.$challenge"
}

/** 치지직 로그인 주소를 만들고 돌아온 딥링크를 읽는다. 안드로이드에 기대지 않아 JVM에서 시험한다. */
object LoginLink {
    private const val AUTHORIZE_URL = "https://chzzk.naver.com/account-interlock"
    private const val SCHEME = "miya"
    private const val HOST = "auth"
    private val TICKET = Regex("^[0-9a-f]{64}$")

    private val base64Url = Base64.getUrlEncoder().withoutPadding()

    fun authorizeUrl(clientId: String, redirectUri: String, state: String): String =
        "$AUTHORIZE_URL?clientId=${encode(clientId)}&redirectUri=${encode(redirectUri)}&state=${encode(state)}"

    fun parseCallback(uri: String): LoginCallback {
        val parsed = runCatching { URI(uri) }.getOrNull() ?: return LoginCallback.NotOurs
        if (!SCHEME.equals(parsed.scheme, ignoreCase = true) || !HOST.equals(parsed.host, ignoreCase = true)) {
            return LoginCallback.NotOurs
        }
        val params = queryOf(parsed.rawQuery)
        val state = params["state"]?.takeIf { it.isNotEmpty() }
        val ticket = params["ticket"]
        return if (params["error"] == null && ticket != null && TICKET.matches(ticket) && state != null) {
            LoginCallback.Ticket(ticket, state)
        } else {
            LoginCallback.Failed(state)
        }
    }

    /**
     * 콜백을 쓸지 정한다. state가 [storedState]와 다르면(또는 저장한 시도가 없으면) 남이 보낸
     * 링크일 수 있으므로 무시한다 — 그래야 진행 중인 정상 로그인을 망치지 않는다.
     */
    fun decideCallback(storedState: String?, cb: LoginCallback): CallbackDecision = when {
        storedState == null -> CallbackDecision.Ignore
        cb is LoginCallback.Ticket && cb.state == storedState -> CallbackDecision.Redeem(cb.ticket)
        cb is LoginCallback.Failed && cb.state == storedState -> CallbackDecision.FailOurs
        else -> CallbackDecision.Ignore
    }

    /** verifier는 32바이트 난수(43자), nonce는 16바이트 난수(22자). 둘 다 base64url, 패딩 없음. */
    fun newPkce(random: SecureRandom): Pkce {
        val verifier = base64Url.encodeToString(ByteArray(32).also(random::nextBytes))
        val nonce = base64Url.encodeToString(ByteArray(16).also(random::nextBytes))
        return Pkce(nonce = nonce, verifier = verifier, challenge = challengeOf(verifier))
    }

    /** PKCE S256: base64url(sha256(verifier)), 패딩 없음. 서버와 같은 계산이다. */
    fun challengeOf(verifier: String): String =
        base64Url.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    private fun queryOf(rawQuery: String?): Map<String, String> =
        rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }.associate { pair ->
            val i = pair.indexOf('=')
            val key = if (i < 0) pair else pair.substring(0, i)
            val value = if (i < 0) "" else pair.substring(i + 1)
            decode(key) to decode(value)
        }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")

    private fun decode(value: String) = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault("")
}
