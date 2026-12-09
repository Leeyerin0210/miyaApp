import { ChzzkApiError, type TokenPair } from "./chzzkOpen.js";
import { StreamerNotLinkedError, type StoredToken } from "./streamerToken.js";
import { encryptToken } from "./tokenCrypto.js";

/** 연동 시작 때 만든 state의 유효 시간. */
export const STATE_TTL_MS = 10 * 60_000;
/** refresh 토큰이 살아 있는 기간(발급·갱신 시점부터). */
export const REFRESH_VALID_MS = 30 * 24 * 60 * 60_000;

/** HttpsError로 바꿀 수 있게 code를 단 오류. firebase-functions에 의존하지 않으려는 것이다. */
export class LinkError extends Error {
  constructor(public code: "permission-denied", message: string) {
    super(message);
  }
}

export type StartDeps = {
  /** admins/{uid} 문서가 있는지. */
  isAdmin(uid: string): Promise<boolean>;
  saveState(state: string, adminUid: string, expiresAtMs: number): Promise<void>;
  /** 32바이트 난수의 hex(64자). */
  randomHex(): string;
  now(): number;
  clientId: string;
  redirectUri: string;
};

/** 관리자만 부를 수 있다. state를 저장하고 치지직 연동 화면 URL을 돌려준다. */
export async function startStreamerLink(deps: StartDeps, uid: string | undefined): Promise<string> {
  if (!uid || !(await deps.isAdmin(uid))) throw new LinkError("permission-denied", "admin only");
  const state = deps.randomHex();
  await deps.saveState(state, uid, deps.now() + STATE_TTL_MS);
  const q = new URLSearchParams({ clientId: deps.clientId, redirectUri: deps.redirectUri, state });
  return `https://chzzk.naver.com/account-interlock?${q.toString()}`;
}

export type CallbackDeps = {
  /** state를 읽고 지우는 일을 한 트랜잭션으로. 없으면 null. */
  consumeState(state: string): Promise<{ adminUid: string; expiresAtMs: number } | null>;
  exchange(code: string, state: string): Promise<TokenPair>;
  getMe(accessToken: string): Promise<{ channelId: string; channelName: string }>;
  /** private/chzzkStreamer 전체를 새로 쓰고 syncStatus/streamer를 남긴다. */
  saveLink(stored: StoredToken, linkedAtMs: number, refreshExpiresAtMs: number): Promise<void>;
  expectedChannelId: string;
  /** TOKEN_ENC_KEY(base64). */
  key: string;
  /** 끝에 슬래시 없는 관리자 웹 주소. */
  adminWebUrl: string;
  now(): number;
  /** 안전한 필드만 넘긴다. 코드·토큰·state는 절대 넘기지 않는다. */
  log: { warn(message: string, fields: Record<string, unknown>): void };
};

const STATE_RE = /^[0-9a-f]{64}$/;

const one = (v: unknown): string | null => (typeof v === "string" && v !== "" ? v : null);

/**
 * 미야 연동 콜백. state를 한 번 쓰고, 코드를 교환해 미야 채널 계정일 때만 토큰을 암호화해 저장한다.
 * 다른 계정이면 아무것도 저장하지 않고 그 계정의 토큰은 버린다. 돌려보낼 관리자 웹 URL을 반환한다.
 */
export async function handleStreamerCallback(deps: CallbackDeps, query: Record<string, unknown>): Promise<string> {
  const base = `${deps.adminWebUrl}/chzzk`;
  const fail = `${base}?error=link_failed`;
  const code = one(query.code);
  const state = one(query.state);
  if (!code || !state) {
    deps.log.warn("streamer link callback rejected", { step: "missing_param" });
    return fail;
  }
  if (!STATE_RE.test(state)) {
    deps.log.warn("streamer link callback rejected", { step: "bad_state_format" });
    return fail;
  }
  let step = "consumeState";
  try {
    const s = await deps.consumeState(state);
    if (!s || s.expiresAtMs <= deps.now()) {
      deps.log.warn("streamer link callback rejected", { step: "bad_state" });
      return fail;
    }
    step = "exchange";
    const tokens = await deps.exchange(code, state);
    step = "getMe";
    const me = await deps.getMe(tokens.accessToken);
    if (me.channelId !== deps.expectedChannelId) {
      deps.log.warn("streamer link callback rejected", { step: "wrong_account" });
      return `${base}?error=wrong_account`;
    }
    step = "saveLink";
    const now = deps.now();
    const stored: StoredToken = {
      access: encryptToken(tokens.accessToken, deps.key),
      refresh: encryptToken(tokens.refreshToken, deps.key),
      expiresAtMs: tokens.expiresAtMs,
      refreshedAtMs: now,
    };
    await deps.saveLink(stored, now, now + REFRESH_VALID_MS);
    return `${base}?linked=1`;
  } catch (e) {
    deps.log.warn("streamer link callback failed", {
      step,
      name: (e as Error)?.name,
      status: e instanceof ChzzkApiError ? e.status : undefined,
    });
    return fail;
  }
}

export type RefreshDeps = {
  /** 실제로 갱신했으면 true, lease가 잡혀 있어 건너뛰었으면 false. */
  forceRefresh(): Promise<boolean>;
  markRefreshed(refreshedAtMs: number, refreshExpiresAtMs: number): Promise<void>;
  now(): number;
  log: {
    error(message: string, fields: Record<string, unknown>): void;
    warn(message: string, fields: Record<string, unknown>): void;
  };
};

/** 정기 갱신. 실패해도 던지지 않고 안전한 필드만 로그한다(재시도해도 소진된 토큰이 살아나지 않는다). */
export async function refreshStreamer(deps: RefreshDeps): Promise<void> {
  try {
    if (!(await deps.forceRefresh())) {
      deps.log.warn("refresh skipped: lease held", {});
      return;
    }
    const now = deps.now();
    await deps.markRefreshed(now, now + REFRESH_VALID_MS);
  } catch (e) {
    if (e instanceof StreamerNotLinkedError) {
      deps.log.warn("streamer token not linked yet; skip refresh", {});
      return;
    }
    deps.log.error("streamer token refresh failed", {
      name: (e as Error)?.name,
      status: e instanceof ChzzkApiError ? e.status : undefined,
    });
  }
}
