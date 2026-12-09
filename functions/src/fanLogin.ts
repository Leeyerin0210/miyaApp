import { effectiveSubMonth } from "./subscription.js";
import type { TokenPair } from "./chzzkOpen.js";

/** 팬 로그인 티켓의 유효 시간. */
export const TICKET_TTL_MS = 5 * 60_000;

const DEEP_LINK = "miya://auth";

/** 안드로이드 앱으로 돌려보내는 딥링크. 값은 항상 URL 인코딩한다. */
function deepLink(params: [string, string][]): string {
  return `${DEEP_LINK}?${params.map(([k, v]) => `${k}=${encodeURIComponent(v)}`).join("&")}`;
}

export type CallbackDeps = {
  exchange(code: string, state: string): Promise<TokenPair>;
  getMe(accessToken: string): Promise<{ channelId: string; channelName: string }>;
  saveTicket(ticket: string, channelId: string, expiresAtMs: number): Promise<void>;
  /** 32바이트 난수의 hex(64자). */
  randomHex(): string;
  now(): number;
};

const one = (v: unknown): string | null => (typeof v === "string" && v !== "" ? v : null);

/**
 * 치지직 인증 콜백. 코드를 교환해 팬의 channelId만 알아내고 일회용 티켓을 만든 뒤
 * 돌려보낼 딥링크 URL을 반환한다. 치지직 토큰은 저장하지 않고 버린다.
 * 토큰·코드·티켓은 로그에 남기지 않는다.
 */
export async function handleCallback(deps: CallbackDeps, query: Record<string, unknown>): Promise<string> {
  const code = one(query.code);
  const state = one(query.state);
  const fail = (): string =>
    deepLink([["error", "login_failed"], ...(state ? ([["state", state]] as [string, string][]) : [])]);
  if (!code || !state) return fail();
  try {
    const tokens = await deps.exchange(code, state);
    const me = await deps.getMe(tokens.accessToken);
    const ticket = deps.randomHex();
    await deps.saveTicket(ticket, me.channelId, deps.now() + TICKET_TTL_MS);
    return deepLink([["ticket", ticket], ["state", state]]);
  } catch {
    return fail();
  }
}

export type TicketData = { channelId: string; expiresAtMs: number };
export type MemberClaimInput = { subMonth: number; grantedSubMonth: number | null; grantedUntilMs: number | null };

export type RedeemDeps = {
  /** 티켓을 읽고 지우는 일을 한 트랜잭션으로. 없으면 null. */
  consumeTicket(ticket: string): Promise<TicketData | null>;
  /** 회원 문서가 없으면 만들고, 있으면 lastSeenAt을 갱신한 뒤 현재 값을 돌려준다. */
  touchMember(uid: string, channelId: string): Promise<MemberClaimInput>;
  auth: {
    getUser(uid: string): Promise<unknown>;
    createUser(uid: string): Promise<unknown>;
    setCustomUserClaims(uid: string, claims: { subMonth: number }): Promise<void>;
    createCustomToken(uid: string): Promise<string>;
  };
  now(): number;
};

/** HttpsError로 바꿀 수 있게 code를 단 오류. firebase-functions에 의존하지 않으려는 것이다. */
export class RedeemError extends Error {
  constructor(public code: "not-found" | "invalid-argument", message: string) {
    super(message);
  }
}

/** 티켓을 한 번 쓰고 Firebase 커스텀 토큰을 돌려준다. 구독 개월수 클레임은 Auth 사용자에 심는다. */
export async function redeem(deps: RedeemDeps, ticket: unknown): Promise<string> {
  if (typeof ticket !== "string" || ticket === "") throw new RedeemError("invalid-argument", "ticket is required");
  const t = await deps.consumeTicket(ticket);
  const now = deps.now();
  if (!t || t.expiresAtMs <= now) throw new RedeemError("not-found", "ticket not found or expired");

  const uid = `chzzk_${t.channelId}`;
  const member = await deps.touchMember(uid, t.channelId);

  try {
    await deps.auth.getUser(uid);
  } catch (e) {
    if ((e as { code?: string }).code !== "auth/user-not-found") throw e;
    await deps.auth.createUser(uid);
  }
  await deps.auth.setCustomUserClaims(uid, { subMonth: effectiveSubMonth(member, now) });
  return deps.auth.createCustomToken(uid);
}
