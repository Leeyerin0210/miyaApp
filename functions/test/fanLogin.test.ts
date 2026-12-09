import { describe, it, expect } from "vitest";
import { handleCallback, redeem, TICKET_TTL_MS, type CallbackDeps, type RedeemDeps } from "../src/fanLogin.js";
import { ChzzkApiError } from "../src/chzzkOpen.js";

const NOW = 1_800_000_000_000;
const HEX64 = "ab".repeat(32);

function callbackDeps(over: Partial<CallbackDeps> = {}) {
  const saved: { ticket: string; channelId: string; expiresAtMs: number }[] = [];
  const deps: CallbackDeps = {
    exchange: async () => ({ accessToken: "AT", refreshToken: "RT", expiresAtMs: NOW + 1000 }),
    getMe: async () => ({ channelId: "ch1", channelName: "이름" }),
    saveTicket: async (ticket, channelId, expiresAtMs) => void saved.push({ ticket, channelId, expiresAtMs }),
    randomHex: () => HEX64,
    now: () => NOW,
    ...over,
  };
  return { deps, saved };
}

describe("handleCallback", () => {
  it("콜백은 티켓을 저장하고 state를 그대로 돌려 딥링크로 보낸다", async () => {
    const { deps, saved } = callbackDeps();
    const url = await handleCallback(deps, { code: "c", state: "s t&=" });
    expect(url).toBe(`miya://auth?ticket=${HEX64}&state=${encodeURIComponent("s t&=")}`);
    expect(saved).toEqual([{ ticket: HEX64, channelId: "ch1", expiresAtMs: NOW + TICKET_TTL_MS }]);
    expect(TICKET_TTL_MS).toBe(5 * 60_000);
  });

  it("코드 교환이 실패하면 error=login_failed로 보낸다", async () => {
    const { deps, saved } = callbackDeps({
      exchange: async () => { throw new ChzzkApiError(401, "bad", "x"); },
    });
    expect(await handleCallback(deps, { code: "c", state: "s" })).toBe("miya://auth?error=login_failed&state=s");
    expect(saved).toEqual([]);
  });

  it("getMe가 실패해도 login_failed", async () => {
    const { deps } = callbackDeps({ getMe: async () => { throw new Error("boom"); } });
    expect(await handleCallback(deps, { code: "c", state: "s" })).toContain("error=login_failed");
  });

  it("code나 state가 없으면 교환 없이 login_failed", async () => {
    let called = false;
    const { deps } = callbackDeps({ exchange: async () => { called = true; throw new Error(); } });
    expect(await handleCallback(deps, { state: "s" })).toBe("miya://auth?error=login_failed&state=s");
    expect(await handleCallback(deps, { code: "c" })).toBe("miya://auth?error=login_failed");
    expect(await handleCallback(deps, { code: ["a", "b"], state: "s" })).toContain("error=login_failed");
    expect(called).toBe(false);
  });
});

type Member = { subMonth: number; grantedSubMonth: number | null; grantedUntilMs: number | null };

function redeemDeps(opts: { tickets?: Record<string, { channelId: string; expiresAtMs: number }>; members?: Record<string, Member>; users?: Set<string>; now?: number } = {}) {
  const tickets = { ...(opts.tickets ?? {}) };
  const members = { ...(opts.members ?? {}) };
  const users = opts.users ?? new Set<string>();
  const log = { created: [] as string[], claims: [] as [string, object][], tokens: [] as [string, unknown][], touched: [] as string[] };
  const deps: RedeemDeps = {
    consumeTicket: async (t) => {
      const v = tickets[t];
      delete tickets[t];
      return v ?? null;
    },
    touchMember: async (uid, channelId) => {
      log.touched.push(`${uid}:${channelId}`);
      if (!members[uid]) members[uid] = { subMonth: 0, grantedSubMonth: null, grantedUntilMs: null };
      return members[uid];
    },
    auth: {
      getUser: async (uid) => {
        if (!users.has(uid)) throw Object.assign(new Error("nf"), { code: "auth/user-not-found" });
      },
      createUser: async (uid) => void (users.add(uid), log.created.push(uid)),
      setCustomUserClaims: async (uid, c) => void log.claims.push([uid, c]),
      createCustomToken: async (uid, ...rest) => (log.tokens.push([uid, rest[0]]), "TOKEN"),
    },
    now: () => opts.now ?? NOW,
  };
  return { deps, log, members, tickets, users };
}

describe("redeem", () => {
  const live = { channelId: "ch1", expiresAtMs: NOW + 1000 };

  it("티켓은 한 번만 쓸 수 있다", async () => {
    const { deps } = redeemDeps({ tickets: { T: live } });
    expect(await redeem(deps, "T")).toBe("TOKEN");
    await expect(redeem(deps, "T")).rejects.toMatchObject({ code: "not-found" });
  });

  it("5분 지난 티켓은 not-found", async () => {
    const { deps, log } = redeemDeps({ tickets: { T: { channelId: "ch1", expiresAtMs: NOW - 1 } } });
    await expect(redeem(deps, "T")).rejects.toMatchObject({ code: "not-found" });
    expect(log.touched).toEqual([]);
  });

  it("티켓 값이 문자열이 아니거나 비면 invalid-argument", async () => {
    const { deps } = redeemDeps();
    await expect(redeem(deps, "")).rejects.toMatchObject({ code: "invalid-argument" });
    await expect(redeem(deps, 5 as any)).rejects.toMatchObject({ code: "invalid-argument" });
  });

  it("처음 온 회원은 members 문서를 만들고 Auth 사용자도 만든다", async () => {
    const { deps, log, members } = redeemDeps({ tickets: { T: live } });
    await redeem(deps, "T");
    expect(log.touched).toEqual(["chzzk_ch1:ch1"]);
    expect(members["chzzk_ch1"]).toBeDefined();
    expect(log.created).toEqual(["chzzk_ch1"]);
  });

  it("이미 있는 Auth 사용자는 다시 만들지 않는다", async () => {
    const { deps, log } = redeemDeps({ tickets: { T: live }, users: new Set(["chzzk_ch1"]) });
    await redeem(deps, "T");
    expect(log.created).toEqual([]);
  });

  it("Auth 조회가 user-not-found 외 오류면 그대로 던진다", async () => {
    const { deps } = redeemDeps({ tickets: { T: live } });
    deps.auth.getUser = async () => { throw new Error("network"); };
    await expect(redeem(deps, "T")).rejects.toThrow("network");
  });

  it("클레임에 현재 effective subMonth를 setCustomUserClaims로 싣고 토큰엔 클레임을 안 싣는다", async () => {
    const { deps, log } = redeemDeps({
      tickets: { T: live },
      members: { chzzk_ch1: { subMonth: 3, grantedSubMonth: 12, grantedUntilMs: NOW + 1 } },
    });
    expect(await redeem(deps, "T")).toBe("TOKEN");
    expect(log.claims).toEqual([["chzzk_ch1", { subMonth: 12 }]]);
    expect(log.tokens).toEqual([["chzzk_ch1", undefined]]);
  });

  it("만료된 부여는 무시하고 새 회원은 0", async () => {
    const a = redeemDeps({
      tickets: { T: live },
      members: { chzzk_ch1: { subMonth: 3, grantedSubMonth: 12, grantedUntilMs: NOW - 1 } },
    });
    await redeem(a.deps, "T");
    expect(a.log.claims[0][1]).toEqual({ subMonth: 3 });
    const b = redeemDeps({ tickets: { T: live } });
    await redeem(b.deps, "T");
    expect(b.log.claims[0][1]).toEqual({ subMonth: 0 });
  });
});
