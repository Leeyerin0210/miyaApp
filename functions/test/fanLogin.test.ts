import { describe, it, expect } from "vitest";
import { createHash } from "node:crypto";
import { Timestamp } from "firebase-admin/firestore";
import { handleCallback, memberClaimInput, newMemberDoc, redeem, TICKET_TTL_MS, type CallbackDeps, type RedeemDeps } from "../src/fanLogin.js";
import { ChzzkApiError } from "../src/chzzkOpen.js";

const NOW = 1_800_000_000_000;
const HEX64 = "ab".repeat(32);
const VERIFIER = "v".repeat(43);
const CHALLENGE = createHash("sha256").update(VERIFIER).digest("base64url");
const STATE = `nonce123.${CHALLENGE}`;

function callbackDeps(over: Partial<CallbackDeps> = {}) {
  const saved: { ticket: string; channelId: string; challenge: string; expiresAtMs: number }[] = [];
  const logs: [string, Record<string, unknown>][] = [];
  const deps: CallbackDeps = {
    exchange: async () => ({ accessToken: "AT", refreshToken: "RT", expiresAtMs: NOW + 1000 }),
    getMe: async () => ({ channelId: "ch1", channelName: "이름" }),
    saveTicket: async (ticket, channelId, challenge, expiresAtMs) => void saved.push({ ticket, channelId, challenge, expiresAtMs }),
    randomHex: () => HEX64,
    now: () => NOW,
    log: { warn: (m, f) => void logs.push([m, f]) },
    ...over,
  };
  return { deps, saved, logs };
}

describe("handleCallback", () => {
  const STATE_ENC = encodeURIComponent(STATE);

  it("콜백은 티켓과 challenge를 저장하고 state를 그대로 돌려 딥링크로 보낸다", async () => {
    const { deps, saved } = callbackDeps();
    const url = await handleCallback(deps, { code: "c", state: STATE });
    expect(url).toBe(`miya://auth?ticket=${HEX64}&state=${STATE_ENC}`);
    expect(saved).toEqual([{ ticket: HEX64, channelId: "ch1", challenge: CHALLENGE, expiresAtMs: NOW + TICKET_TTL_MS }]);
    expect(TICKET_TTL_MS).toBe(5 * 60_000);
  });

  it("코드 교환이 실패하면 error=login_failed로 보내고 안전한 필드만 로그한다", async () => {
    const { deps, saved, logs } = callbackDeps({
      exchange: async () => { throw new ChzzkApiError(401, "SECRET-BODY", "x"); },
    });
    expect(await handleCallback(deps, { code: "SECRETCODE", state: STATE })).toBe(`miya://auth?error=login_failed&state=${STATE_ENC}`);
    expect(saved).toEqual([]);
    expect(logs).toHaveLength(1);
    expect(logs[0][1]).toEqual({ step: "exchange", name: "ChzzkApiError", status: 401 });
    const dump = JSON.stringify(logs);
    for (const secret of ["SECRETCODE", "SECRET-BODY", "AT", STATE, CHALLENGE, "nonce123"]) {
      expect(dump).not.toContain(secret === "AT" ? '"AT"' : secret);
    }
  });

  it("getMe가 실패해도 login_failed, step을 로그한다", async () => {
    const { deps, logs } = callbackDeps({ getMe: async () => { throw new Error("boom"); } });
    expect(await handleCallback(deps, { code: "c", state: STATE })).toContain("error=login_failed");
    expect(logs[0][1]).toEqual({ step: "getMe", name: "Error", status: undefined });
  });

  it("code나 state가 없으면 교환 없이 login_failed, 값 없이 로그", async () => {
    let called = false;
    const { deps, logs } = callbackDeps({ exchange: async () => { called = true; throw new Error(); } });
    expect(await handleCallback(deps, { state: STATE })).toBe(`miya://auth?error=login_failed&state=${STATE_ENC}`);
    expect(await handleCallback(deps, { code: "c" })).toBe("miya://auth?error=login_failed");
    expect(await handleCallback(deps, { code: ["a", "b"], state: STATE })).toContain("error=login_failed");
    expect(called).toBe(false);
    expect(logs.map((l) => l[1])).toEqual([{ step: "missing_param" }, { step: "missing_param" }, { step: "missing_param" }]);
  });

  it("challenge 없는 state나 형식이 틀린 challenge는 login_failed", async () => {
    let called = false;
    const { deps } = callbackDeps({ exchange: async () => { called = true; throw new Error(); } });
    for (const state of ["nonce", "nonce.", "nonce.short", `nonce.${CHALLENGE}=`, `n.${"!".repeat(43)}`, `n.${CHALLENGE}x`]) {
      expect(await handleCallback(deps, { code: "c", state })).toContain("error=login_failed");
    }
    expect(called).toBe(false);
  });
});

type Member = { subMonth: number; grantedSubMonth: number | null; grantedUntilMs: number | null };
type Ticket = { channelId: string; expiresAtMs: number; challenge: string };

function redeemDeps(opts: { tickets?: Record<string, Ticket>; members?: Record<string, Member>; users?: Set<string>; now?: number } = {}) {
  const tickets = { ...(opts.tickets ?? {}) };
  const members = { ...(opts.members ?? {}) };
  const users = opts.users ?? new Set<string>();
  const log = { created: [] as string[], claims: [] as [string, object][], tokens: [] as [string, unknown][], touched: [] as string[], saved: [] as [string, number][], consumed: 0 };
  const deps: RedeemDeps = {
    consumeTicket: async (t) => {
      log.consumed++;
      const v = tickets[t];
      delete tickets[t];
      return v ?? null;
    },
    touchMember: async (uid, channelId) => {
      log.touched.push(`${uid}:${channelId}`);
      if (!members[uid]) members[uid] = { subMonth: 0, grantedSubMonth: null, grantedUntilMs: null };
      return members[uid];
    },
    saveClaim: async (uid, claim) => void log.saved.push([uid, claim]),
    auth: {
      getUser: async (uid) => {
        if (!users.has(uid)) throw Object.assign(new Error("nf"), { code: "auth/user-not-found" });
      },
      createUser: async (uid) => void (users.add(uid), log.created.push(uid)),
      setCustomUserClaims: async (uid, c) => void log.claims.push([uid, c]),
      createCustomToken: async (uid, ...rest: unknown[]) => (log.tokens.push([uid, rest[0]]), "TOKEN"),
    },
    now: () => opts.now ?? NOW,
  };
  return { deps, log, members, tickets, users };
}

describe("redeem", () => {
  const live: Ticket = { channelId: "ch1", expiresAtMs: NOW + 1000, challenge: CHALLENGE };
  const T = HEX64;

  it("티켓은 한 번만 쓸 수 있다", async () => {
    const { deps } = redeemDeps({ tickets: { [T]: live } });
    expect(await redeem(deps, T, VERIFIER)).toBe("TOKEN");
    await expect(redeem(deps, T, VERIFIER)).rejects.toMatchObject({ code: "not-found" });
  });

  it("틀린 verifier는 permission-denied이고 티켓은 지워져 다시 못 쓴다", async () => {
    const { deps, log, tickets } = redeemDeps({ tickets: { [T]: live } });
    await expect(redeem(deps, T, "w".repeat(43))).rejects.toMatchObject({ code: "permission-denied" });
    expect(tickets[T]).toBeUndefined();
    expect(log.touched).toEqual([]);
    await expect(redeem(deps, T, VERIFIER)).rejects.toMatchObject({ code: "not-found" });
  });

  it("5분 지난 티켓은 not-found", async () => {
    const { deps, log } = redeemDeps({ tickets: { [T]: { ...live, expiresAtMs: NOW - 1 } } });
    await expect(redeem(deps, T, VERIFIER)).rejects.toMatchObject({ code: "not-found" });
    expect(log.touched).toEqual([]);
  });

  it("티켓·verifier 형식이 틀리면 저장소에 닿기 전에 invalid-argument", async () => {
    const { deps, log } = redeemDeps();
    for (const t of ["", "T", HEX64.toUpperCase(), HEX64 + "a", 5, undefined]) {
      await expect(redeem(deps, t, VERIFIER)).rejects.toMatchObject({ code: "invalid-argument" });
    }
    for (const v of ["", "short", "v".repeat(129), "v".repeat(42) + "!", 5, undefined]) {
      await expect(redeem(deps, T, v)).rejects.toMatchObject({ code: "invalid-argument" });
    }
    expect(log.consumed).toBe(0);
  });

  it("처음 온 회원은 members 문서를 만들고 Auth 사용자도 만든다", async () => {
    const { deps, log, members } = redeemDeps({ tickets: { [T]: live } });
    await redeem(deps, T, VERIFIER);
    expect(log.touched).toEqual(["chzzk_ch1:ch1"]);
    expect(members["chzzk_ch1"]).toBeDefined();
    expect(log.created).toEqual(["chzzk_ch1"]);
  });

  it("이미 있는 Auth 사용자는 다시 만들지 않는다", async () => {
    const { deps, log } = redeemDeps({ tickets: { [T]: live }, users: new Set(["chzzk_ch1"]) });
    await redeem(deps, T, VERIFIER);
    expect(log.created).toEqual([]);
  });

  it("Auth 조회가 user-not-found 외 오류면 그대로 던진다", async () => {
    const { deps } = redeemDeps({ tickets: { [T]: live } });
    deps.auth.getUser = async () => { throw new Error("network"); };
    await expect(redeem(deps, T, VERIFIER)).rejects.toThrow("network");
  });

  it("클레임에 현재 effective subMonth를 setCustomUserClaims로 싣고 토큰엔 클레임을 안 싣는다", async () => {
    const { deps, log } = redeemDeps({
      tickets: { [T]: live },
      members: { chzzk_ch1: { subMonth: 3, grantedSubMonth: 12, grantedUntilMs: NOW + 1 } },
    });
    expect(await redeem(deps, T, VERIFIER)).toBe("TOKEN");
    expect(log.claims).toEqual([["chzzk_ch1", { subMonth: 12 }]]);
    expect(log.saved).toEqual([["chzzk_ch1", 12]]); // 문서에도 실은 값을 남긴다
    expect(log.tokens).toEqual([["chzzk_ch1", undefined]]);
  });

  it("만료된 부여는 무시하고 새 회원은 0", async () => {
    const a = redeemDeps({
      tickets: { [T]: live },
      members: { chzzk_ch1: { subMonth: 3, grantedSubMonth: 12, grantedUntilMs: NOW - 1 } },
    });
    await redeem(a.deps, T, VERIFIER);
    expect(a.log.claims[0][1]).toEqual({ subMonth: 3 });
    const b = redeemDeps({ tickets: { [T]: live } });
    await redeem(b.deps, T, VERIFIER);
    expect(b.log.claims[0][1]).toEqual({ subMonth: 0 });
  });
});

describe("members 문서 모양", () => {
  it("새 회원 문서는 정해진 필드만 갖고 channelName이 없다", () => {
    const d = newMemberDoc("ch1", NOW);
    expect(Object.keys(d).sort()).toEqual([
      "channelId", "claim", "createdAt", "followDate", "grantNote", "grantedSubMonth", "grantedUntil",
      "lastSeenAt", "subMonth", "subscribed", "syncedAt", "tier",
    ]);
    expect(d).toMatchObject({
      channelId: "ch1", subscribed: false, subMonth: 0, claim: 0, tier: null, followDate: null,
      syncedAt: null, grantedSubMonth: null, grantedUntil: null, grantNote: null,
    });
    expect(d.createdAt).toEqual(Timestamp.fromMillis(NOW));
    expect(d.lastSeenAt).toEqual(Timestamp.fromMillis(NOW));
    expect(d).not.toHaveProperty("channelName");
  });

  it("memberClaimInput은 grantedUntil Timestamp를 ms로 바꾸고 빈 값은 기본값", () => {
    expect(memberClaimInput({ subMonth: 4, grantedSubMonth: 9, grantedUntil: Timestamp.fromMillis(NOW) }))
      .toEqual({ subMonth: 4, grantedSubMonth: 9, grantedUntilMs: NOW });
    expect(memberClaimInput({ subMonth: 2, grantedSubMonth: null, grantedUntil: null }))
      .toEqual({ subMonth: 2, grantedSubMonth: null, grantedUntilMs: null });
    expect(memberClaimInput({})).toEqual({ subMonth: 0, grantedSubMonth: null, grantedUntilMs: null });
  });
});
