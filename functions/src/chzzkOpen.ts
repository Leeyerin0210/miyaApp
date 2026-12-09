import type { Follower, Subscriber } from "./subscription.js";

const BASE = "https://openapi.chzzk.naver.com";
const TIMEOUT_MS = 10_000;
const PAGE_SIZE = 50;

export type TokenPair = { accessToken: string; refreshToken: string; expiresAtMs: number };

/** 치지직 Open API 실패. 토큰·비밀값은 메시지에 싣지 않는다. 401은 code = "INVALID_TOKEN". */
export class ChzzkApiError extends Error {
  constructor(readonly status: number, readonly code: string) {
    super(`chzzk open api ${status} ${code}`);
    this.name = "ChzzkApiError";
  }
}

async function request(fetchImpl: typeof fetch, path: string, init: RequestInit): Promise<any> {
  const res = await fetchImpl(`${BASE}${path}`, { ...init, signal: AbortSignal.timeout(TIMEOUT_MS) });
  if (!res.ok) throw new ChzzkApiError(res.status, res.status === 401 ? "INVALID_TOKEN" : `HTTP_${res.status}`);
  const body: any = await res.json();
  // HTTP는 200이어도 본문 code로 오류를 알리는 경우를 막는다.
  if (body?.code !== 200) throw new ChzzkApiError(res.status, `BODY_${body?.code}`);
  if (body.content == null || typeof body.content !== "object") throw new Error("unexpected response shape");
  return body.content;
}

/** 숫자 또는 숫자 문자열만 받는다. null·빈 문자열·boolean이 0으로 둔갑하지 않게 한다. */
function toFiniteNumber(v: unknown): number | null {
  if (typeof v === "string" && v.trim() === "") return null;
  if (typeof v !== "number" && typeof v !== "string") return null;
  const n = Number(v);
  return Number.isFinite(n) ? n : null;
}

function toTokenPair(content: any): TokenPair {
  const { accessToken, refreshToken, expiresIn } = content;
  const seconds = toFiniteNumber(expiresIn);
  if (typeof accessToken !== "string" || typeof refreshToken !== "string" || seconds === null || seconds <= 0) {
    throw new Error("unexpected token response shape");
  }
  return { accessToken, refreshToken, expiresAtMs: Date.now() + seconds * 1000 };
}

function postToken(fetchImpl: typeof fetch, payload: Record<string, string>): Promise<TokenPair> {
  return request(fetchImpl, "/auth/v1/token", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  }).then(toTokenPair);
}

export function exchangeCode(
  p: { clientId: string; clientSecret: string; code: string; state: string },
  fetchImpl: typeof fetch = fetch,
): Promise<TokenPair> {
  return postToken(fetchImpl, {
    grantType: "authorization_code",
    clientId: p.clientId,
    clientSecret: p.clientSecret,
    code: p.code,
    state: p.state,
  });
}

export function refreshTokens(
  p: { clientId: string; clientSecret: string; refreshToken: string },
  fetchImpl: typeof fetch = fetch,
): Promise<TokenPair> {
  return postToken(fetchImpl, {
    grantType: "refresh_token",
    refreshToken: p.refreshToken,
    clientId: p.clientId,
    clientSecret: p.clientSecret,
  });
}

const bearer = (accessToken: string) => ({ headers: { Authorization: `Bearer ${accessToken}` } });

export async function getMe(
  accessToken: string,
  fetchImpl: typeof fetch = fetch,
): Promise<{ channelId: string; channelName: string }> {
  const c = await request(fetchImpl, "/open/v1/users/me", bearer(accessToken));
  if (typeof c.channelId !== "string" || c.channelId === "" || typeof c.channelName !== "string") {
    throw new Error("unexpected users/me response shape");
  }
  return { channelId: c.channelId, channelName: c.channelName };
}

/**
 * 구독자/팔로워 목록을 끝까지 읽는다. 한 페이지라도 실패하면 throw하고 부분 결과는 돌려주지 않는다.
 * 부분 목록으로 회원 갱신을 하면 멀쩡한 구독자가 해지로 판정되기 때문이다.
 */
export async function listAll<T>(
  path: "/open/v1/channels/subscribers" | "/open/v1/channels/followers",
  accessToken: string,
  map: (raw: any) => T,
  fetchImpl: typeof fetch = fetch,
  maxPages = 2000,
): Promise<T[]> {
  const out: T[] = [];
  for (let page = 0; page < maxPages; page++) {
    const c = await request(fetchImpl, `${path}?page=${page}&size=${PAGE_SIZE}`, bearer(accessToken));
    if (!Array.isArray(c.data)) throw new Error("unexpected list response shape");
    for (const raw of c.data) out.push(map(raw));
    if (c.data.length < PAGE_SIZE) return out;
  }
  throw new Error(`maxPages ${maxPages} exceeded`);
}

function requireChannelId(raw: any): string {
  if (typeof raw?.channelId !== "string" || raw.channelId === "") throw new Error("missing channelId");
  return raw.channelId;
}

/** 이름은 저장하지 않으므로 버린다. */
export function toSubscriber(raw: any): Subscriber {
  const channelId = requireChannelId(raw);
  // 잘못된 행이 0개월로 둔갑하면 구독자가 잠기므로 던져서 동기화를 중단한다.
  const month = toFiniteNumber(raw.month);
  if (month === null || month < 0) throw new Error("invalid month");
  return { channelId, month, tierNo: typeof raw.tierNo === "number" ? raw.tierNo : null };
}

export function toFollower(raw: any): Follower {
  const channelId = requireChannelId(raw);
  if (typeof raw.createdDate !== "string" || raw.createdDate === "") throw new Error("missing createdDate");
  return { channelId, createdDate: raw.createdDate };
}
