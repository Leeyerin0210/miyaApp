import { describe, it, expect } from "vitest";
import { randomBytes } from "node:crypto";
import { encryptToken, decryptToken } from "../src/tokenCrypto.js";
import {
  getStreamerAccessToken, forceRefresh, StreamerNotLinkedError,
  type StoredToken, type StreamerTokenDeps,
} from "../src/streamerToken.js";
import type { TokenPair } from "../src/chzzkOpen.js";

const KEY = randomBytes(32).toString("base64");
const NOW = 1_000_000_000;
const HOUR = 3_600_000;

function setup(initial: StoredToken | null, refreshImpl?: (r: string) => Promise<TokenPair>) {
  let doc = initial;
  let tail: Promise<unknown> = Promise.resolve();
  const refreshCalls: string[] = [];
  const deps: StreamerTokenDeps = {
    key: KEY,
    now: () => NOW,
    // 직렬화된 가짜 트랜잭션: 앞선 트랜잭션이 커밋된 뒤에 다음 fn이 돈다.
    runTransaction<T>(fn: (tx: any) => Promise<T>): Promise<T> {
      const run = tail.then(async () => {
        let pending: StoredToken | undefined;
        const result = await fn({ read: async () => doc, write: (t: StoredToken) => { pending = t; } });
        if (pending) doc = pending;
        return result;
      });
      tail = run.catch(() => undefined);
      return run;
    },
    async refresh(refreshToken) {
      refreshCalls.push(refreshToken);
      await new Promise((r) => setTimeout(r, 5));
      return refreshImpl
        ? refreshImpl(refreshToken)
        : { accessToken: "new-access", refreshToken: "new-refresh", expiresAtMs: NOW + 24 * HOUR };
    },
  };
  return { deps, refreshCalls, doc: () => doc };
}

const stored = (expiresAtMs: number): StoredToken => ({
  access: encryptToken("old-access", KEY),
  refresh: encryptToken("old-refresh", KEY),
  expiresAtMs,
  refreshedAtMs: NOW - HOUR,
});

describe("getStreamerAccessToken", () => {
  it("남은 시간이 충분하면 갱신하지 않는다", async () => {
    const s = setup(stored(NOW + 2 * HOUR));
    expect(await getStreamerAccessToken(s.deps)).toBe("old-access");
    expect(s.refreshCalls).toEqual([]);
  });

  it("부족하면 한 번 갱신하고 새 토큰을 저장한다", async () => {
    const s = setup(stored(NOW + 10 * 60_000));
    expect(await getStreamerAccessToken(s.deps)).toBe("new-access");
    expect(s.refreshCalls).toEqual(["old-refresh"]);
    const d = s.doc()!;
    expect(d.access).not.toContain("new-access");
    expect(decryptToken(d.access, KEY)).toBe("new-access");
    expect(decryptToken(d.refresh, KEY)).toBe("new-refresh");
    expect(d.expiresAtMs).toBe(NOW + 24 * HOUR);
    expect(d.refreshedAtMs).toBe(NOW);
  });

  it("minValidMs를 바꿀 수 있다", async () => {
    const s = setup(stored(NOW + 2 * HOUR));
    expect(await getStreamerAccessToken(s.deps, { minValidMs: 3 * HOUR })).toBe("new-access");
  });

  it("동시에 두 번 불려도 refresh는 한 번만 부른다", async () => {
    const s = setup(stored(NOW + 10 * 60_000));
    const [a, b] = await Promise.all([getStreamerAccessToken(s.deps), getStreamerAccessToken(s.deps)]);
    expect(s.refreshCalls).toHaveLength(1);
    expect(a).toBe("new-access");
    expect(b).toBe("new-access");
  });

  it("갱신이 실패하면 저장을 바꾸지 않고 던진다", async () => {
    const initial = stored(NOW + 10 * 60_000);
    const s = setup(initial, async () => { throw new Error("boom"); });
    await expect(getStreamerAccessToken(s.deps)).rejects.toThrow("boom");
    expect(s.doc()).toBe(initial);
  });

  it("연동 전이면 StreamerNotLinkedError", async () => {
    const s = setup(null);
    await expect(getStreamerAccessToken(s.deps)).rejects.toBeInstanceOf(StreamerNotLinkedError);
    await expect(forceRefresh(s.deps)).rejects.toBeInstanceOf(StreamerNotLinkedError);
  });
});

describe("forceRefresh", () => {
  it("남은 시간과 상관없이 갱신해 저장한다", async () => {
    const s = setup(stored(NOW + 20 * HOUR));
    await forceRefresh(s.deps);
    expect(s.refreshCalls).toEqual(["old-refresh"]);
    expect(decryptToken(s.doc()!.access, KEY)).toBe("new-access");
  });
});
