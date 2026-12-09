import { createHash, timingSafeEqual } from "node:crypto";
import { Timestamp } from "firebase-admin/firestore";
import { effectiveSubMonth } from "./subscription.js";
import { ChzzkApiError, type TokenPair } from "./chzzkOpen.js";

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
  saveTicket(ticket: string, channelId: string, challenge: string, expiresAtMs: number): Promise<void>;
  /** 32바이트 난수의 hex(64자). */
  randomHex(): string;
  now(): number;
  /** 안전한 필드만 넘긴다. 코드·토큰·티켓·state는 절대 넘기지 않는다. */
  log: { warn(message: string, fields: Record<string, unknown>): void };
};

const CHALLENGE_RE = /^[A-Za-z0-9_-]{43}$/;
const TICKET_RE = /^[0-9a-f]{64}$/;
const VERIFIER_RE = /^[A-Za-z0-9\-._~]{43,128}$/;

/** PKCE S256: base64url(sha256(verifier)), 패딩 없음. */
const challengeOf = (verifier: string) => createHash("sha256").update(verifier).digest("base64url");

/** state는 "<nonce>.<challenge>". 마지막 "." 뒤가 challenge다. 형식이 틀리면 null. */
function challengeFromState(state: string): string | null {
  const i = state.lastIndexOf(".");
  if (i < 0) return null;
  const c = state.slice(i + 1);
  return CHALLENGE_RE.test(c) ? c : null;
}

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
  if (!code || !state) {
    deps.log.warn("fan login callback rejected", { step: "missing_param" });
    return fail();
  }
  const challenge = challengeFromState(state);
  if (!challenge) {
    deps.log.warn("fan login callback rejected", { step: "bad_challenge" });
    return fail();
  }
  let step = "exchange";
  try {
    const tokens = await deps.exchange(code, state);
    step = "getMe";
    const me = await deps.getMe(tokens.accessToken);
    step = "saveTicket";
    const ticket = deps.randomHex();
    await deps.saveTicket(ticket, me.channelId, challenge, deps.now() + TICKET_TTL_MS);
    return deepLink([["ticket", ticket], ["state", state]]);
  } catch (e) {
    deps.log.warn("fan login callback failed", {
      step,
      name: (e as Error)?.name,
      status: e instanceof ChzzkApiError ? e.status : undefined,
    });
    return fail();
  }
}

export type TicketData = { channelId: string; expiresAtMs: number; challenge: string };
export type MemberClaimInput = { subMonth: number; grantedSubMonth: number | null; grantedUntilMs: number | null };

export type RedeemDeps = {
  /** 티켓을 읽고 지우는 일을 한 트랜잭션으로. 없으면 null. verifier가 틀려도 이미 지워진 뒤다. */
  consumeTicket(ticket: string): Promise<TicketData | null>;
  /** 회원 문서가 없으면 만들고, 있으면 lastSeenAt을 갱신한 뒤 현재 값을 돌려준다. */
  touchMember(uid: string, channelId: string): Promise<MemberClaimInput>;
  /** 클레임에 실은 값을 회원 문서에 기록한다(동기화가 어긋남을 감지하는 기준). */
  saveClaim(uid: string, claim: number): Promise<void>;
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
  constructor(public code: "not-found" | "invalid-argument" | "permission-denied", message: string) {
    super(message);
  }
}

/** 티켓을 한 번 쓰고 Firebase 커스텀 토큰을 돌려준다. 구독 개월수 클레임은 Auth 사용자에 심는다. */
export async function redeem(deps: RedeemDeps, ticket: unknown, verifier: unknown): Promise<string> {
  if (typeof ticket !== "string" || !TICKET_RE.test(ticket)) throw new RedeemError("invalid-argument", "bad ticket");
  if (typeof verifier !== "string" || !VERIFIER_RE.test(verifier)) throw new RedeemError("invalid-argument", "bad verifier");
  const t = await deps.consumeTicket(ticket);
  const now = deps.now();
  if (!t || t.expiresAtMs <= now) throw new RedeemError("not-found", "ticket not found or expired");
  const got = Buffer.from(challengeOf(verifier));
  const want = Buffer.from(t.challenge);
  if (got.length !== want.length || !timingSafeEqual(got, want)) {
    throw new RedeemError("permission-denied", "verifier mismatch");
  }

  const uid = `chzzk_${t.channelId}`;
  const member = await deps.touchMember(uid, t.channelId);

  try {
    await deps.auth.getUser(uid);
  } catch (e) {
    if ((e as { code?: string }).code !== "auth/user-not-found") throw e;
    await deps.auth.createUser(uid);
  }
  const claim = effectiveSubMonth(member, now);
  await deps.auth.setCustomUserClaims(uid, { subMonth: claim });
  await deps.saveClaim(uid, claim);
  return deps.auth.createCustomToken(uid);
}

/** 처음 온 회원의 members 문서. channelName은 저장하지 않는다. */
export function newMemberDoc(channelId: string, nowMs: number) {
  const now = Timestamp.fromMillis(nowMs);
  return {
    channelId,
    subscribed: false,
    subMonth: 0,
    claim: 0,
    tier: null,
    followDate: null,
    syncedAt: null,
    grantedSubMonth: null,
    grantedUntil: null,
    grantNote: null,
    createdAt: now,
    lastSeenAt: now,
  };
}

/** 저장된 members 문서에서 클레임 계산에 필요한 값만 뽑는다. grantedUntil(Timestamp)은 ms로 바꾼다. */
export function memberClaimInput(data: {
  subMonth?: number;
  grantedSubMonth?: number | null;
  grantedUntil?: { toMillis(): number } | null;
}): MemberClaimInput {
  return {
    subMonth: data.subMonth ?? 0,
    grantedSubMonth: data.grantedSubMonth ?? null,
    grantedUntilMs: data.grantedUntil?.toMillis() ?? null,
  };
}
