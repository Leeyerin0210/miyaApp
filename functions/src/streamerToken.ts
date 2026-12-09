import { randomUUID } from "node:crypto";
import { logger } from "firebase-functions";
import type { Firestore } from "firebase-admin/firestore";
import type { TokenPair } from "./chzzkOpen.js";
import { decryptToken, encryptToken } from "./tokenCrypto.js";

/** access/refresh는 encryptToken으로 암호화한 값. leaseId/leaseUntilMs는 갱신 중임을 알리는 표식. */
export type StoredToken = {
  access: string;
  refresh: string;
  expiresAtMs: number;
  refreshedAtMs: number;
  leaseId?: string;
  leaseUntilMs?: number;
};

export type StreamerTx = { read(): Promise<StoredToken | null>; write(t: StoredToken): void };

export type StreamerTokenDeps = {
  runTransaction<T>(fn: (tx: StreamerTx) => Promise<T>): Promise<T>;
  refresh(refreshToken: string): Promise<TokenPair>;
  now(): number;
  sleep(ms: number): Promise<void>;
  key: string;
};

export class StreamerNotLinkedError extends Error {
  constructor() {
    super("streamer chzzk token is not linked");
  }
}

/** 다른 호출이 갱신 중이고 기다려도 새 토큰이 나오지 않았을 때. */
export class StreamerTokenBusyError extends Error {
  constructor() {
    super("streamer token refresh is in progress elsewhere");
  }
}

/** 미야 토큰 문서. 클라이언트 접근은 보안 규칙이 막는다. */
export const STREAMER_DOC_PATH = "private/chzzkStreamer";

// 안전 전제: deps.refresh는 LEASE_MS보다 한참 일찍 끝나야 한다(chzzkOpen의 10초 타임아웃이 보장).
const LEASE_MS = 60_000;
const COMMIT_ATTEMPTS = 3;
const WAIT_STEP_MS = 500;
const WAIT_STEPS = 20; // 약 10초

type Claim =
  | { kind: "fresh"; access: string }
  | { kind: "busy"; stored: StoredToken }
  | { kind: "claimed"; leaseId: string; refreshToken: string; startedAtMs: number };

const leaseActive = (t: StoredToken, now: number) => t.leaseUntilMs !== undefined && t.leaseUntilMs > now;

/**
 * 1단계(트랜잭션 A): 토큰이 충분하면 그대로, 남의 lease가 살아 있으면 busy, 아니면 lease를 잡는다.
 * 콜백에는 바깥 부수효과가 없어 트랜잭션이 재시도돼도 안전하다. minValidMs가 null이면 항상 갱신 대상이다.
 */
function claim(deps: StreamerTokenDeps, minValidMs: number | null): Promise<Claim> {
  return deps.runTransaction<Claim>(async (tx) => {
    const t = await tx.read();
    if (!t) throw new StreamerNotLinkedError();
    const now = deps.now();
    if (minValidMs !== null && t.expiresAtMs - now >= minValidMs) {
      return { kind: "fresh", access: decryptToken(t.access, deps.key) };
    }
    if (leaseActive(t, now)) return { kind: "busy", stored: t };
    const leaseId = randomUUID();
    tx.write({ ...t, leaseId, leaseUntilMs: now + LEASE_MS });
    return { kind: "claimed", leaseId, refreshToken: decryptToken(t.refresh, deps.key), startedAtMs: now };
  });
}

/** 3단계(트랜잭션 B): 내 lease가 남아 있거나 저장값이 내 시작보다 오래됐을 때만 새 토큰을 쓴다. */
function commitOnce(deps: StreamerTokenDeps, c: Extract<Claim, { kind: "claimed" }>, next: TokenPair): Promise<void> {
  return deps.runTransaction(async (tx) => {
    const t = await tx.read();
    if (!t) return; // 문서가 사라졌다(연동 해제 중). 되살리지 않는다.
    if (t.leaseId !== c.leaseId && t.refreshedAtMs >= c.startedAtMs) return; // 남이 더 새로 썼다
    tx.write({
      access: encryptToken(next.accessToken, deps.key),
      refresh: encryptToken(next.refreshToken, deps.key),
      expiresAtMs: next.expiresAtMs,
      refreshedAtMs: deps.now(),
    });
  });
}

/** refresh 뒤의 저장은 토큰이 이미 소진된 상태라 실패하면 재연동이 필요하다. 세 번까지 시도한다. */
async function commit(deps: StreamerTokenDeps, c: Extract<Claim, { kind: "claimed" }>, next: TokenPair): Promise<void> {
  for (let attempt = 1; ; attempt++) {
    try {
      return await commitOnce(deps, c, next);
    } catch (e) {
      if (attempt >= COMMIT_ATTEMPTS) {
        logger.error("streamer token commit failed after refresh; relink required");
        throw e;
      }
    }
  }
}

/** 갱신 실패 시 내 lease만 걷는다. 실패해도 원래 오류를 가리지 않는다. */
async function releaseLease(deps: StreamerTokenDeps, leaseId: string): Promise<void> {
  try {
    await deps.runTransaction(async (tx) => {
      const t = await tx.read();
      if (!t || t.leaseId !== leaseId) return;
      const { leaseId: _l, leaseUntilMs: _u, ...rest } = t;
      tx.write(rest);
    });
  } catch {
    // 최선 노력. lease는 60초 뒤 스스로 만료된다.
  }
}

/** 2단계: 트랜잭션 밖에서 refresh를 정확히 한 번 부르고 결과를 커밋한다. */
async function refreshClaimed(deps: StreamerTokenDeps, c: Extract<Claim, { kind: "claimed" }>): Promise<string> {
  let next: TokenPair;
  try {
    next = await deps.refresh(c.refreshToken);
  } catch (e) {
    await releaseLease(deps, c.leaseId);
    throw e;
  }
  await commit(deps, c, next);
  return next.accessToken;
}

/** 남의 갱신을 기다린다. 새 토큰이 나오면 돌려주고, 끝내 안 나오면 던진다. */
async function waitForRefresh(deps: StreamerTokenDeps, before: StoredToken): Promise<string> {
  for (let i = 0; i < WAIT_STEPS; i++) {
    await deps.sleep(WAIT_STEP_MS);
    const t = await deps.runTransaction((tx) => tx.read());
    if (!t) throw new StreamerNotLinkedError();
    if (t.refreshedAtMs !== before.refreshedAtMs) return decryptToken(t.access, deps.key);
  }
  throw new StreamerTokenBusyError();
}

/**
 * 남은 시간이 minValidMs 이상이면 저장된 access를 그대로 쓰고, 아니면 갱신한다.
 * refresh는 lease를 잡은 호출 하나만, 트랜잭션 밖에서 한 번 부른다(일회용 refresh 토큰 보호).
 */
export async function getStreamerAccessToken(
  deps: StreamerTokenDeps,
  { minValidMs = 3_600_000 }: { minValidMs?: number } = {},
): Promise<string> {
  const c = await claim(deps, minValidMs);
  if (c.kind === "fresh") return c.access;
  if (c.kind === "claimed") return refreshClaimed(deps, c);
  if (c.stored.expiresAtMs > deps.now()) return decryptToken(c.stored.access, deps.key);
  return waitForRefresh(deps, c.stored);
}

/** 스케줄용. 남은 시간과 상관없이 갱신한다. 실제로 갱신했으면 true, 다른 갱신이 진행 중이라 건너뛰었으면 false. */
export async function forceRefresh(deps: StreamerTokenDeps): Promise<boolean> {
  const c = await claim(deps, null);
  if (c.kind !== "claimed") return false;
  await refreshClaimed(deps, c);
  return true;
}

/** Firestore `private/chzzkStreamer` 문서에 runTransaction을 묶는 어댑터. */
export function firestoreStreamerDeps(
  db: Firestore,
  refresh: StreamerTokenDeps["refresh"],
  key: string,
): StreamerTokenDeps {
  const ref = db.doc(STREAMER_DOC_PATH);
  return {
    key,
    refresh,
    now: () => Date.now(),
    sleep: (ms) => new Promise((r) => setTimeout(r, ms)),
    runTransaction: (fn) =>
      db.runTransaction((t) =>
        fn({
          read: async () => {
            const snap = await t.get(ref);
            return snap.exists ? (snap.data() as StoredToken) : null;
          },
          write: (v) => { t.set(ref, v); },
        }),
      ),
  };
}
