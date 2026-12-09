import { describe, it, expect } from "vitest";
import { randomBytes } from "node:crypto";
import { encryptToken, decryptToken } from "../src/tokenCrypto.js";
import {
  getStreamerAccessToken, forceRefresh, StreamerNotLinkedError,
  StreamerTokenBusyError, type StoredToken, type StreamerTokenDeps,
} from "../src/streamerToken.js";
import type { TokenPair } from "../src/chzzkOpen.js";

const KEY = randomBytes(32).toString("base64");
const NOW = 1_000_000_000;
const HOUR = 3_600_000;

function setup(initial: StoredToken | null, refreshImpl?: (r: string) => Promise<TokenPair>, opts: { retryTx?: boolean } = {}) {
  let doc = initial;
  let tail: Promise<unknown> = Promise.resolve();
  const refreshCalls: string[] = [];
  const deps: StreamerTokenDeps = {
    key: KEY,
    now: () => NOW,
    sleep: (ms) => new Promise((r) => setTimeout(r, Math.min(ms, 1))),
    // 직렬화된 가짜 트랜잭션: 앞선 트랜잭션이 커밋된 뒤에 다음 fn이 돈다.
    runTransaction<T>(fn: (tx: any) => Promise<T>): Promise<T> {
      const run = tail.then(async () => {
        let pending: StoredToken | undefined;
        const attempt = () => { pending = undefined; return fn({ read: async () => doc, write: (t: StoredToken) => { pending = t; } }); };
        if (opts.retryTx) await attempt(); // 경합 재시도 모사: 첫 실행 결과는 버려진다
        const result = await attempt();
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
  return { deps, refreshCalls, doc: () => doc, setDoc: (d: StoredToken | null) => { doc = d; } };
}

const stored = (expiresAtMs: number, extra: Partial<StoredToken> = {}): StoredToken => ({
  access: encryptToken("old-access", KEY),
  refresh: encryptToken("old-refresh", KEY),
  expiresAtMs,
  refreshedAtMs: NOW - HOUR,
  ...extra,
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

  it("동시에 두 번 불려도 refresh는 한 번만 부르고 둘 다 새 토큰을 받는다", async () => {
    const s = setup(stored(NOW - 1000));
    const [a, b] = await Promise.all([getStreamerAccessToken(s.deps), getStreamerAccessToken(s.deps)]);
    expect(s.refreshCalls).toHaveLength(1);
    expect(a).toBe("new-access");
    expect(b).toBe("new-access");
    expect(s.doc()!.leaseId).toBeUndefined();
  });

  it("트랜잭션 콜백이 두 번 돌아도(재시도) refresh는 한 번이다", async () => {
    const s = setup(stored(NOW + 10 * 60_000), undefined, { retryTx: true });
    expect(await getStreamerAccessToken(s.deps)).toBe("new-access");
    expect(s.refreshCalls).toEqual(["old-refresh"]);
  });

  it("다른 호출이 갱신 중이고 access가 아직 유효하면 기다리지 않고 현재 값을 돌려준다", async () => {
    const s = setup(stored(NOW + 10 * 60_000, { leaseId: "x", leaseUntilMs: NOW + 30_000 }));
    expect(await getStreamerAccessToken(s.deps)).toBe("old-access");
    expect(s.refreshCalls).toEqual([]);
  });

  it("갱신 중인데 access도 만료됐고 끝내 안 바뀌면 StreamerTokenBusyError", async () => {
    const s = setup(stored(NOW - 1000, { leaseId: "x", leaseUntilMs: NOW + 30_000 }));
    await expect(getStreamerAccessToken(s.deps)).rejects.toBeInstanceOf(StreamerTokenBusyError);
    expect(s.refreshCalls).toEqual([]);
  });

  it("죽은 실행이 남긴 만료된 lease는 넘겨받는다", async () => {
    const s = setup(stored(NOW - 1000, { leaseId: "dead", leaseUntilMs: NOW - 1 }));
    expect(await getStreamerAccessToken(s.deps)).toBe("new-access");
    expect(s.refreshCalls).toHaveLength(1);
    expect(s.doc()!.leaseId).toBeUndefined();
  });

  it("갱신이 실패하면 lease를 걷고 토큰은 그대로 둔 채 던진다", async () => {
    const initial = stored(NOW + 10 * 60_000);
    const s = setup(initial, async () => { throw new Error("boom"); });
    await expect(getStreamerAccessToken(s.deps)).rejects.toThrow("boom");
    expect(s.doc()).toEqual(initial);
  });

  it("연동 전이면 StreamerNotLinkedError", async () => {
    const s = setup(null);
    await expect(getStreamerAccessToken(s.deps)).rejects.toBeInstanceOf(StreamerNotLinkedError);
    await expect(forceRefresh(s.deps)).rejects.toBeInstanceOf(StreamerNotLinkedError);
  });
});

describe("갱신 중 저장이 바뀐 경우", () => {
  const pair = (access: string): TokenPair => ({ accessToken: access, refreshToken: "r-" + access, expiresAtMs: NOW + 24 * HOUR });

  it("lease를 남이 가져갔어도 저장값이 우리 시작보다 오래됐으면 우리 토큰을 쓴다", async () => {
    const holder: { s?: ReturnType<typeof setup> } = {};
    const s = holder.s = setup(stored(NOW - 1000), async () => {
      s.setDoc({ ...s.doc()!, leaseId: "other", leaseUntilMs: NOW + 60_000 });
      return pair("mine");
    });
    await getStreamerAccessToken(s.deps);
    expect(decryptToken(s.doc()!.access, KEY)).toBe("mine");
    expect(s.doc()!.leaseId).toBeUndefined();
  });

  it("남이 더 새 토큰을 썼으면 그쪽을 지킨다", async () => {
    const theirs: StoredToken = { ...stored(NOW + 24 * HOUR), access: encryptToken("theirs", KEY), refreshedAtMs: NOW, leaseId: undefined };
    delete theirs.leaseId;
    const s = setup(stored(NOW - 1000), async () => { s.setDoc(theirs); return pair("mine"); });
    await getStreamerAccessToken(s.deps);
    expect(decryptToken(s.doc()!.access, KEY)).toBe("theirs");
  });

  it("문서가 지워졌으면 되살리지 않는다", async () => {
    const s = setup(stored(NOW - 1000), async () => { s.setDoc(null); return pair("mine"); });
    await getStreamerAccessToken(s.deps);
    expect(s.doc()).toBeNull();
  });
});

describe("forceRefresh", () => {
  it("남은 시간과 상관없이 갱신해 저장한다", async () => {
    const s = setup(stored(NOW + 20 * HOUR));
    expect(await forceRefresh(s.deps)).toBe(true);
    expect(s.refreshCalls).toEqual(["old-refresh"]);
    expect(decryptToken(s.doc()!.access, KEY)).toBe("new-access");
  });

  it("다른 갱신이 진행 중이면 그냥 돌아온다", async () => {
    const s = setup(stored(NOW + 20 * HOUR, { leaseId: "x", leaseUntilMs: NOW + 30_000 }));
    expect(await forceRefresh(s.deps)).toBe(false);
    expect(s.refreshCalls).toEqual([]);
  });
});
