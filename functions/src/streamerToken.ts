import type { Firestore } from "firebase-admin/firestore";
import type { TokenPair } from "./chzzkOpen.js";
import { decryptToken, encryptToken } from "./tokenCrypto.js";

/** access/refresh는 encryptToken으로 암호화한 값. */
export type StoredToken = { access: string; refresh: string; expiresAtMs: number; refreshedAtMs: number };

export type StreamerTx = { read(): Promise<StoredToken | null>; write(t: StoredToken): void };

export type StreamerTokenDeps = {
  runTransaction<T>(fn: (tx: StreamerTx) => Promise<T>): Promise<T>;
  refresh(refreshToken: string): Promise<TokenPair>;
  now(): number;
  key: string;
};

export class StreamerNotLinkedError extends Error {
  constructor() {
    super("streamer chzzk token is not linked");
  }
}

/** 미야 토큰 문서. 클라이언트 접근은 보안 규칙이 막는다. */
export const STREAMER_DOC_PATH = "private/chzzkStreamer";

/** 트랜잭션 안에서 읽은 값을 갱신해 저장하고 새 access를 돌려준다. refresh 토큰은 일회용이다. */
async function refreshInTx(deps: StreamerTokenDeps, tx: StreamerTx, current: StoredToken): Promise<string> {
  const next = await deps.refresh(decryptToken(current.refresh, deps.key));
  tx.write({
    access: encryptToken(next.accessToken, deps.key),
    refresh: encryptToken(next.refreshToken, deps.key),
    expiresAtMs: next.expiresAtMs,
    refreshedAtMs: deps.now(),
  });
  return next.accessToken;
}

/**
 * 남은 시간이 minValidMs 이상이면 저장된 access를 그대로 쓰고, 아니면 갱신한다.
 * 갱신은 트랜잭션 안에서 다시 읽어 여전히 부족할 때만 하므로 동시 호출에도 refresh는 한 번만 나간다.
 */
export async function getStreamerAccessToken(
  deps: StreamerTokenDeps,
  { minValidMs = 3_600_000 }: { minValidMs?: number } = {},
): Promise<string> {
  const enough = (t: StoredToken) => t.expiresAtMs - deps.now() >= minValidMs;

  const fast = await deps.runTransaction(async (tx) => {
    const t = await tx.read();
    if (!t) throw new StreamerNotLinkedError();
    return enough(t) ? decryptToken(t.access, deps.key) : null;
  });
  if (fast !== null) return fast;

  return deps.runTransaction(async (tx) => {
    const t = await tx.read();
    if (!t) throw new StreamerNotLinkedError();
    if (enough(t)) return decryptToken(t.access, deps.key);
    return refreshInTx(deps, tx, t);
  });
}

/** 스케줄용. 남은 시간과 상관없이 트랜잭션 안에서 갱신한다. */
export async function forceRefresh(deps: StreamerTokenDeps): Promise<void> {
  await deps.runTransaction(async (tx) => {
    const t = await tx.read();
    if (!t) throw new StreamerNotLinkedError();
    await refreshInTx(deps, tx, t);
  });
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
