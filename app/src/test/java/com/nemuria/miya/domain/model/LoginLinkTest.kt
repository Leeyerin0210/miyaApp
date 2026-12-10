package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

class LoginLinkTest {

    private val ticket = "0123456789abcdef".repeat(4)
    private val state = "nonce123.E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"

    @Test fun `인증 주소에 clientId redirectUri state가 들어간다`() {
        val url = LoginLink.authorizeUrl(
            clientId = "client-1",
            redirectUri = "https://example.com/cb?x=1",
            state = state,
        )
        assertTrue(url.startsWith("https://chzzk.naver.com/account-interlock?"))
        assertTrue(url.contains("clientId=client-1"))
        assertTrue(url.contains("redirectUri=https%3A%2F%2Fexample.com%2Fcb%3Fx%3D1"))
        assertTrue(url.contains("state=$state"))
    }

    @Test fun `티켓 콜백을 읽는다`() {
        assertEquals(
            LoginCallback.Ticket(ticket, state),
            LoginLink.parseCallback("miya://auth?ticket=$ticket&state=$state"),
        )
    }

    @Test fun `인코딩된 state도 풀어서 읽는다`() {
        assertEquals(
            LoginCallback.Ticket(ticket, "a b"),
            LoginLink.parseCallback("miya://auth?ticket=$ticket&state=a%20b"),
        )
    }

    @Test fun `error 콜백은 Failed`() {
        assertEquals(
            LoginCallback.Failed(state),
            LoginLink.parseCallback("miya://auth?error=login_failed&state=$state"),
        )
        assertEquals(LoginCallback.Failed(null), LoginLink.parseCallback("miya://auth?error=login_failed"))
    }

    @Test fun `티켓 형식이 틀리면 Failed`() {
        assertEquals(LoginCallback.Failed(state), LoginLink.parseCallback("miya://auth?ticket=XYZ&state=$state"))
        assertEquals(
            LoginCallback.Failed(state),
            LoginLink.parseCallback("miya://auth?ticket=${ticket.uppercase()}&state=$state"),
        )
        assertEquals(LoginCallback.Failed(null), LoginLink.parseCallback("miya://auth?ticket=$ticket"))
    }

    @Test fun `다른 스킴은 NotOurs`() {
        assertEquals(LoginCallback.NotOurs, LoginLink.parseCallback("https://auth?ticket=$ticket&state=$state"))
        assertEquals(LoginCallback.NotOurs, LoginLink.parseCallback("miya://other?ticket=$ticket&state=$state"))
        assertEquals(LoginCallback.NotOurs, LoginLink.parseCallback("not a uri"))
    }

    @Test fun `challenge는 RFC 7636 부록 B 값과 같다`() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            LoginLink.challengeOf("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test fun `새 PKCE는 서버가 받는 형식이다`() {
        val random = SecureRandom()
        val pkce = LoginLink.newPkce(random)
        assertTrue(pkce.verifier.matches(Regex("^[A-Za-z0-9\\-._~]{43,128}$")))
        assertTrue(pkce.challenge.matches(Regex("^[A-Za-z0-9_-]{43}$")))
        assertEquals(LoginLink.challengeOf(pkce.verifier), pkce.challenge)
        assertTrue(pkce.nonce.isNotEmpty() && !pkce.nonce.contains('.'))
        assertEquals("${pkce.nonce}.${pkce.challenge}", pkce.state)
        assertNotEquals(pkce.verifier, LoginLink.newPkce(random).verifier)
    }

    @Test fun `저장한 state가 없으면 Ignore`() {
        assertEquals(CallbackDecision.Ignore, LoginLink.decideCallback(null, LoginCallback.Ticket(ticket, state)))
        assertEquals(CallbackDecision.Ignore, LoginLink.decideCallback(null, LoginCallback.Failed(state)))
    }

    @Test fun `state가 다르면 Ignore`() {
        assertEquals(CallbackDecision.Ignore, LoginLink.decideCallback("other", LoginCallback.Ticket(ticket, state)))
        assertEquals(CallbackDecision.Ignore, LoginLink.decideCallback("other", LoginCallback.Failed(state)))
        assertEquals(CallbackDecision.Ignore, LoginLink.decideCallback(state, LoginCallback.Failed(null)))
        assertEquals(CallbackDecision.Ignore, LoginLink.decideCallback(state, LoginCallback.NotOurs))
    }

    @Test fun `state가 같고 티켓이면 Redeem`() {
        assertEquals(CallbackDecision.Redeem(ticket), LoginLink.decideCallback(state, LoginCallback.Ticket(ticket, state)))
    }

    @Test fun `state가 같고 실패면 FailOurs`() {
        assertEquals(CallbackDecision.FailOurs, LoginLink.decideCallback(state, LoginCallback.Failed(state)))
    }
}
