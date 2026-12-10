import { describe, it, expect, vi } from "vitest";
import {
  deleteMyData, grantSubMonth, MemberError, refreshNow, runFollowerSync, runSubscriberSync,
  type GrantDeps, type RefreshNowDeps, type SubscriberSyncDeps, type SyncStatus,
} from "../src/memberSync.js";
import type { MemberSnapshot } from "../src/subscription.js";

const NOW = 1_800_000_000_000;
const HOUR = 3_600_000;

const member = (uid: string, over: Partial<MemberSnapshot> = {}): MemberSnapshot => ({
  uid, channelId: uid.replace("chzzk_", ""), subscribed: false, subMonth: 0, tier: null,
  grantedSubMonth: null, grantedUntilMs: null, followDate: null, claim: 0, ...over,
});

/** 회원이 아닌 구독자. 목록이 비지 않게 해 빈 목록 방어에 걸리지 않게 한다. */
const outsider = { channelId: "outsider", month: 1, tierNo: 1 };

const log = () => ({ info: vi.fn(), warn: vi.fn(), error: vi.fn() });

function syncDeps(members: MemberSnapshot[], over: Partial<SubscriberSyncDeps> = {}, status: SyncStatus = { lastSubscriberSyncAt: null, lastFollowerSyncAt: null }) {
  const writes: Array<{ uid: string; fields: any }> = [];
  const claims: Array<[string, number]> = [];
  const statusWrites: Partial<SyncStatus>[] = [];
  const l = log();
  const deps: SubscriberSyncDeps = {
    getAccessToken: async () => "tok",
    listSubscribers: async () => [],
    readMembers: async () => members,
    writeMembers: async (items) => void writes.push(...items),
    setClaims: async (uid, c) => void claims.push([uid, c.subMonth]),
    readStatus: async () => status,
    writeStatus: async (p) => void statusWrites.push(p),
    now: () => NOW,
    log: l,
    ...over,
  };
  return { deps, writes, claims, statusWrites, log: l };
}

describe("runSubscriberSync", () => {
  it("목록을 못 받으면 회원 문서와 클레임을 건드리지 않는다", async () => {
    const m = member("chzzk_a", { subscribed: true, subMonth: 3, claim: 3 });
    const t = syncDeps([m], { listSubscribers: async () => { throw new Error("boom"); } });
    await expect(runSubscriberSync(t.deps)).rejects.toThrow("boom");
    expect(t.writes).toEqual([]);
    expect(t.claims).toEqual([]);
    expect(t.statusWrites).toEqual([]);
    expect(t.log.warn).toHaveBeenCalled();
  });

  it("토큰을 못 얻어도 아무것도 쓰지 않는다", async () => {
    const t = syncDeps([member("chzzk_a", { subMonth: 3 })], { getAccessToken: async () => { throw new Error("busy"); } });
    await expect(runSubscriberSync(t.deps)).rejects.toThrow("busy");
    expect(t.writes).toEqual([]);
    expect(t.claims).toEqual([]);
  });

  it("구독자 목록이 비었는데 구독 중인 회원이 있으면 아무것도 쓰지 않고 던진다", async () => {
    const t = syncDeps([member("chzzk_a", { subscribed: true, subMonth: 3, tier: 1, claim: 3 }), member("chzzk_b")]);
    await expect(runSubscriberSync(t.deps)).rejects.toThrow();
    expect(t.writes).toEqual([]);
    expect(t.claims).toEqual([]);
    expect(t.statusWrites).toEqual([]);
    expect(t.log.error).toHaveBeenCalledWith("subscriber list empty but members subscribed; skipping", expect.anything());
  });

  it("구독 중인 회원이 없으면 빈 목록도 정상으로 처리한다(공개 전)", async () => {
    const t = syncDeps([member("chzzk_a", { claim: null })]);
    const r = await runSubscriberSync(t.deps);
    expect(r).toEqual({ members: 1, subscribers: 0 });
    expect(t.claims).toEqual([["chzzk_a", 0]]);
    expect(t.statusWrites).toEqual([{ lastSubscriberSyncAt: NOW }]);
    expect(t.log.error).not.toHaveBeenCalled();
  });

  it("구독이 끝난 회원은 클레임이 0으로 내려간다", async () => {
    const t = syncDeps([member("chzzk_a", { subscribed: true, subMonth: 3, tier: 1, claim: 3 })], { listSubscribers: async () => [outsider] });
    const r = await runSubscriberSync(t.deps);
    expect(r).toEqual({ members: 1, subscribers: 1 });
    expect(t.claims).toEqual([["chzzk_a", 0]]);
    expect(t.writes).toEqual([{ uid: "chzzk_a", fields: { subscribed: false, subMonth: 0, tier: null, claim: 0, syncedAtMs: NOW } }]);
    expect(t.statusWrites).toEqual([{ lastSubscriberSyncAt: NOW }]);
  });

  it("클레임이 그대로인 회원은 setCustomUserClaims를 부르지 않고, 안 바뀐 회원은 쓰지 않는다", async () => {
    const same = member("chzzk_a", { subscribed: true, subMonth: 5, tier: 1, claim: 5 });
    const tierOnly = member("chzzk_b", { subscribed: true, subMonth: 5, tier: 1, claim: 5 });
    const t = syncDeps([same, tierOnly], {
      listSubscribers: async () => [
        { channelId: "a", month: 5, tierNo: 1 },
        { channelId: "b", month: 5, tierNo: 2 },
      ],
    });
    await runSubscriberSync(t.deps);
    expect(t.claims).toEqual([]);
    expect(t.writes.map((w) => w.uid)).toEqual(["chzzk_b"]);
  });

  it("운영자 부여가 살아 있으면 구독이 끝나도 클레임은 그대로(부여 값)다", async () => {
    const m = member("chzzk_a", { subscribed: true, subMonth: 3, grantedSubMonth: 6, grantedUntilMs: NOW + HOUR, claim: 6 });
    const t = syncDeps([m], { listSubscribers: async () => [outsider] });
    await runSubscriberSync(t.deps);
    expect(t.claims).toEqual([]);
    expect(t.writes).toHaveLength(1);
  });

  it("부여가 만료됐으면 구독 값이 그대로여도 다음 동기화가 클레임을 0으로 내린다", async () => {
    const m = member("chzzk_a", { grantedSubMonth: 6, grantedUntilMs: NOW - 1, claim: 6 });
    const t = syncDeps([m]);
    await runSubscriberSync(t.deps);
    expect(t.claims).toEqual([["chzzk_a", 0]]);
    expect(t.writes[0].fields.claim).toBe(0);
  });

  it("클레임만 바뀌고 다른 필드가 그대로여도 claim을 문서에 쓴다", async () => {
    const m = member("chzzk_a", { claim: null });
    const t = syncDeps([m]);
    await runSubscriberSync(t.deps);
    expect(t.claims).toEqual([["chzzk_a", 0]]);
    expect(t.writes).toHaveLength(1);
  });

  it("Auth 사용자가 없는 회원은 건너뛰고 나머지는 계속한다", async () => {
    const a = member("chzzk_a", { subscribed: true, subMonth: 3, claim: 3 });
    const b = member("chzzk_b", { subscribed: true, subMonth: 3, claim: 3 });
    const t = syncDeps([a, b], {
      listSubscribers: async () => [outsider],
      setClaims: async (uid) => {
        if (uid === "chzzk_a") throw Object.assign(new Error("x"), { code: "auth/user-not-found" });
      },
    });
    await runSubscriberSync(t.deps);
    expect(t.writes.map((w) => w.uid)).toEqual(["chzzk_b"]);
    expect(t.statusWrites).toEqual([{ lastSubscriberSyncAt: NOW }]);
  });

  it("다른 클레임 오류는 던지고 실행 시각을 남기지 않는다", async () => {
    const t = syncDeps([member("chzzk_a", { subscribed: true, subMonth: 3, claim: 3 })], {
      listSubscribers: async () => [outsider],
      setClaims: async () => { throw new Error("auth down"); },
    });
    await expect(runSubscriberSync(t.deps)).rejects.toThrow("auth down");
    expect(t.writes).toEqual([]);
    expect(t.statusWrites).toEqual([]);
  });

  it("마지막 동기화가 24시간 넘었으면 가져오기 전에 error를 남긴다", async () => {
    const t = syncDeps([], { listSubscribers: async () => { throw new Error("down"); } },
      { lastSubscriberSyncAt: NOW - 25 * HOUR, lastFollowerSyncAt: null });
    await expect(runSubscriberSync(t.deps)).rejects.toThrow();
    expect(t.log.error).toHaveBeenCalledWith("subscriber sync stale", { hours: 25 });
  });

  it("24시간 안이면 error를 남기지 않는다", async () => {
    const t = syncDeps([], {}, { lastSubscriberSyncAt: NOW - 2 * HOUR, lastFollowerSyncAt: null });
    await runSubscriberSync(t.deps);
    expect(t.log.error).not.toHaveBeenCalled();
  });
});

describe("runFollowerSync", () => {
  const base = (members: MemberSnapshot[], listFollowers: any) => {
    const writes: any[] = [];
    const statusWrites: any[] = [];
    return {
      writes, statusWrites,
      deps: {
        getAccessToken: async () => "tok", listFollowers, readMembers: async () => members,
        writeFollowDates: async (i: any) => void writes.push(...i),
        readStatus: async () => ({ lastSubscriberSyncAt: null, lastFollowerSyncAt: null }),
        writeStatus: async (p: any) => void statusWrites.push(p),
        now: () => NOW, log: log(),
      },
    };
  };

  it("바뀐 followDate만 쓴다", async () => {
    const t = base([member("chzzk_a"), member("chzzk_b", { followDate: "2026-01-01" })],
      async () => [{ channelId: "a", createdDate: "2026-02-02" }, { channelId: "b", createdDate: "2026-01-01" }]);
    await runFollowerSync(t.deps);
    expect(t.writes).toEqual([{ uid: "chzzk_a", followDate: "2026-02-02" }]);
    expect(t.statusWrites).toEqual([{ lastFollowerSyncAt: NOW }]);
  });

  it("목록 실패 시 아무것도 쓰지 않는다", async () => {
    const t = base([member("chzzk_a", { followDate: "2026-01-01" })], async () => { throw new Error("x"); });
    await expect(runFollowerSync(t.deps)).rejects.toThrow();
    expect(t.writes).toEqual([]);
    expect(t.statusWrites).toEqual([]);
  });
});

describe("follower stale", () => {
  const run = async (ageH: number) => {
    const l = log();
    await runFollowerSync({
      getAccessToken: async () => "t", listFollowers: async () => [], readMembers: async () => [],
      writeFollowDates: async () => {}, readStatus: async () => ({ lastSubscriberSyncAt: null, lastFollowerSyncAt: NOW - ageH * HOUR }),
      writeStatus: async () => {}, now: () => NOW, log: l,
    });
    return l;
  };
  it("30시간은 울리지 않고 49시간은 울린다", async () => {
    expect((await run(30)).error).not.toHaveBeenCalled();
    expect((await run(49)).error).toHaveBeenCalledWith("follower sync stale", { hours: 49 });
  });
});

describe("refreshNow", () => {
  function deps(over: { lastRefreshAtMs?: number | null; lastSync?: number | null; runSync?: () => Promise<void> } = {}) {
    let m = member("chzzk_a", { subscribed: true, subMonth: 2 });
    let status: SyncStatus = { lastSubscriberSyncAt: over.lastSync ?? null, lastFollowerSyncAt: null };
    const touched: number[] = [];
    let reservedAt: number | null = over.lastSync != null ? NOW - 10_000 : null;
    const runSync = vi.fn(over.runSync ?? (async () => {
      m = member("chzzk_a", { subscribed: true, subMonth: 3 });
      status = { ...status, lastSubscriberSyncAt: NOW };
    }));
    const d: RefreshNowDeps = {
      readMember: async () => ({ member: m, lastRefreshAtMs: over.lastRefreshAtMs ?? null }),
      touchRefresh: async (_u, at) => void touched.push(at),
      reserveSync: async (at) => {
        if (reservedAt !== null && at - reservedAt < 60_000) return false;
        reservedAt = at;
        return true;
      },
      readStatus: async () => status,
      runSync, now: () => NOW, log: log(),
    };
    return { d, runSync, touched };
  }

  it("익명 세션과 로그인 없음은 부를 수 없다", async () => {
    const t = deps();
    await expect(refreshNow(t.d, undefined)).rejects.toMatchObject({ code: "unauthenticated" });
    await expect(refreshNow(t.d, "anonUid123")).rejects.toMatchObject({ code: "permission-denied" });
    expect(t.runSync).not.toHaveBeenCalled();
  });

  it("처음 부르면 동기화하고 새 값을 돌려준다", async () => {
    const t = deps();
    expect(await refreshNow(t.d, "chzzk_a")).toEqual({ subMonth: 3, subscribed: true, syncedAt: NOW });
    expect(t.touched).toEqual([NOW]);
  });

  it("유저가 60초 안에 다시 부르면 동기화하지 않는다", async () => {
    const t = deps({ lastRefreshAtMs: NOW - 30_000 });
    expect(await refreshNow(t.d, "chzzk_a")).toEqual({ subMonth: 2, subscribed: true, syncedAt: null });
    expect(t.runSync).not.toHaveBeenCalled();
    expect(t.touched).toEqual([]);
  });

  it("전체 동기화가 60초 안이면 동기화하지 않는다", async () => {
    const t = deps({ lastSync: NOW - 10_000 });
    const r = await refreshNow(t.d, "chzzk_a");
    expect(r.syncedAt).toBe(NOW - 10_000);
    expect(t.runSync).not.toHaveBeenCalled();
  });

  it("동기화가 실패해도 시도가 기록돼 다른 유저의 다음 호출은 동기화하지 않는다", async () => {
    const t = deps({ runSync: async () => { throw new Error("down"); } });
    await refreshNow(t.d, "chzzk_a");
    expect(t.runSync).toHaveBeenCalledTimes(1);
    const other = { ...t.d, readMember: async () => ({ member: member("chzzk_b"), lastRefreshAtMs: null }) };
    await refreshNow(other, "chzzk_b");
    expect(t.runSync).toHaveBeenCalledTimes(1);
  });

  it("동시에 두 호출이 와도 동기화는 한 번만 한다", async () => {
    const t = deps();
    await Promise.all([refreshNow(t.d, "chzzk_a"), refreshNow(t.d, "chzzk_a")]);
    expect(t.runSync).toHaveBeenCalledTimes(1);
  });

  it("동기화가 실패하면 현재 값과 stale:true를 돌려준다", async () => {
    const t = deps({ runSync: async () => { throw new Error("down"); } });
    expect(await refreshNow(t.d, "chzzk_a")).toEqual({ subMonth: 2, subscribed: true, syncedAt: null, stale: true });
    expect(t.touched).toEqual([NOW]);
  });
});

describe("grantSubMonth", () => {
  function deps(over: Partial<GrantDeps> = {}) {
    const grants: any[] = [];
    const claims: Array<[string, number]> = [];
    const d: GrantDeps = {
      isAdmin: async (u) => u === "admin1",
      readMember: async (u) => (u === "chzzk_a" ? member("chzzk_a", { subscribed: true, subMonth: 2 }) : null),
      writeGrant: async (u, g) => void grants.push([u, g]), // claim 포함
      setClaims: async (u, c) => void claims.push([u, c.subMonth]),
      now: () => NOW, log: log(), ...over,
    };
    return { d, grants, claims };
  }
  const input = { uid: "chzzk_a", months: 6, untilMs: NOW + HOUR, note: "이벤트" };

  it("관리자가 아니면 거부하고 아무것도 쓰지 않는다", async () => {
    const t = deps();
    await expect(grantSubMonth(t.d, "user1", input)).rejects.toMatchObject({ code: "permission-denied" });
    await expect(grantSubMonth(t.d, undefined, input)).rejects.toMatchObject({ code: "unauthenticated" });
    expect(t.grants).toEqual([]);
    expect(t.claims).toEqual([]);
  });

  it("저장 후 클레임을 부여 값으로 다시 맞춘다", async () => {
    const t = deps();
    await grantSubMonth(t.d, "admin1", input);
    expect(t.grants).toEqual([["chzzk_a", { grantedSubMonth: 6, grantedUntilMs: NOW + HOUR, grantNote: "이벤트", claim: 6 }]]);
    expect(t.claims).toEqual([["chzzk_a", 6]]);
  });

  it("months=0이면 회수하고 실제 구독 값으로 되돌린다", async () => {
    const t = deps();
    await grantSubMonth(t.d, "admin1", { uid: "chzzk_a", months: 0 });
    expect(t.grants).toEqual([["chzzk_a", { grantedSubMonth: null, grantedUntilMs: null, grantNote: null, claim: 2 }]]);
    expect(t.claims).toEqual([["chzzk_a", 2]]);
  });

  it("클레임 설정이 실패하면 문서를 쓰지 않는다", async () => {
    const t = deps({ setClaims: async () => { throw new Error("auth down"); } });
    await expect(grantSubMonth(t.d, "admin1", input)).rejects.toThrow("auth down");
    expect(t.grants).toEqual([]);
  });

  it.each([
    ["uid 형식", { ...input, uid: "abc" }, "invalid-argument"],
    ["개월 소수", { ...input, months: 1.5 }, "invalid-argument"],
    ["개월 초과", { ...input, months: 121 }, "invalid-argument"],
    ["개월 음수", { ...input, months: -1 }, "invalid-argument"],
    ["만료 없음", { ...input, untilMs: undefined }, "invalid-argument"],
    ["만료가 과거", { ...input, untilMs: NOW - 1 }, "invalid-argument"],
    ["메모 길이", { ...input, note: "a".repeat(201) }, "invalid-argument"],
    ["없는 회원", { ...input, uid: "chzzk_zzz" }, "not-found"],
  ])("잘못된 입력은 거부한다: %s", async (_n, data, code) => {
    const t = deps();
    await expect(grantSubMonth(t.d, "admin1", data)).rejects.toMatchObject({ code });
    expect(t.grants).toEqual([]);
  });
});

describe("deleteMyData", () => {
  it("문서와 Auth 사용자를 지운다", async () => {
    const calls: string[] = [];
    const r = await deleteMyData({ deleteMember: async (u) => void calls.push(`m:${u}`), deleteUser: async (u) => void calls.push(`u:${u}`) }, "chzzk_a");
    expect(r).toEqual({ ok: true });
    expect(calls).toEqual(["m:chzzk_a", "u:chzzk_a"]);
  });

  it("Auth 사용자가 이미 없어도 성공한다", async () => {
    const r = await deleteMyData({
      deleteMember: async () => {},
      deleteUser: async () => { throw Object.assign(new Error("x"), { code: "auth/user-not-found" }); },
    }, "chzzk_a");
    expect(r).toEqual({ ok: true });
  });

  it("익명 uid는 거부한다", async () => {
    const del = vi.fn();
    await expect(deleteMyData({ deleteMember: del, deleteUser: del }, "anon1")).rejects.toBeInstanceOf(MemberError);
    expect(del).not.toHaveBeenCalled();
  });
});
