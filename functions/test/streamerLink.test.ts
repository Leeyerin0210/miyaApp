import { describe, it, expect } from "vitest";
import { randomBytes } from "node:crypto";
import { decryptToken } from "../src/tokenCrypto.js";
import { ChzzkApiError } from "../src/chzzkOpen.js";
import { StreamerNotLinkedError, type StoredToken } from "../src/streamerToken.js";
import {
  handleStreamerCallback, refreshStreamer, startStreamerLink, STATE_TTL_MS, REFRESH_VALID_MS,
  type CallbackDeps, type RefreshDeps, type StartDeps,
} from "../src/streamerLink.js";

const NOW = 1_800_000_000_000;
const KEY = randomBytes(32).toString("base64");
const HEX64 = "cd".repeat(32);
const WEB = "https://miya.web.app";

function startDeps(over: Partial<StartDeps> = {}) {
  const saved: { state: string; adminUid: string; expiresAtMs: number }[] = [];
  const deps: StartDeps = {
    isAdmin: async (uid) => uid === "admin1",
    saveState: async (state, adminUid, expiresAtMs) => void saved.push({ state, adminUid, expiresAtMs }),
    randomHex: () => HEX64,
    now: () => NOW,
    clientId: "SCID",
    redirectUri: "https://fn.example/chzzkStreamerCallback",
    ...over,
  };
  return { deps, saved };
}

describe("startStreamerLink", () => {
  it("관리자가 아니면 permission-denied", async () => {
    const { deps, saved } = startDeps();
    await expect(startStreamerLink(deps, "fan1")).rejects.toMatchObject({ code: "permission-denied" });
    expect(saved).toEqual([]);
  });

  it("로그인하지 않았으면 permission-denied", async () => {
    const { deps } = startDeps();
    await expect(startStreamerLink(deps, undefined)).rejects.toMatchObject({ code: "permission-denied" });
  });

  it("관리자면 state를 10분짜리로 저장하고 연동 URL을 돌려준다", async () => {
    const { deps, saved } = startDeps();
    const url = await startStreamerLink(deps, "admin1");
    expect(saved).toEqual([{ state: HEX64, adminUid: "admin1", expiresAtMs: NOW + STATE_TTL_MS }]);
    expect(STATE_TTL_MS).toBe(10 * 60_000);
    expect(url).toBe(
      "https://chzzk.naver.com/account-interlock?clientId=SCID" +
        `&redirectUri=${encodeURIComponent("https://fn.example/chzzkStreamerCallback")}&state=${HEX64}`,
    );
  });
});

function callbackDeps(over: Partial<CallbackDeps> = {}) {
  const linked: { stored: StoredToken; linkedAtMs: number; refreshExpiresAtMs: number }[] = [];
  const logs: [string, Record<string, unknown>][] = [];
  const exchanged: [string, string][] = [];
  const deps: CallbackDeps = {
    consumeState: async (s) => (s === HEX64 ? { adminUid: "admin1", expiresAtMs: NOW + 1000 } : null),
    exchange: async (code, state) => {
      exchanged.push([code, state]);
      return { accessToken: "AT", refreshToken: "RT", expiresAtMs: NOW + 86_400_000 };
    },
    getMe: async () => ({ channelId: "miya", channelName: "미야" }),
    saveLink: async (stored, linkedAtMs, refreshExpiresAtMs) => void linked.push({ stored, linkedAtMs, refreshExpiresAtMs }),
    expectedChannelId: "miya",
    key: KEY,
    adminWebUrl: WEB,
    now: () => NOW,
    log: { warn: (m, f) => void logs.push([m, f]) },
    ...over,
  };
  return { deps, linked, logs, exchanged };
}

describe("handleStreamerCallback", () => {
  it("미야 계정이면 암호화해 저장하고 linked=1로 보낸다", async () => {
    const { deps, linked, exchanged } = callbackDeps();
    const url = await handleStreamerCallback(deps, { code: "c", state: HEX64 });
    expect(url).toBe(`${WEB}/chzzk?linked=1`);
    expect(exchanged).toEqual([["c", HEX64]]);
    expect(linked).toHaveLength(1);
    const { stored, linkedAtMs, refreshExpiresAtMs } = linked[0];
    expect(stored.access).not.toContain("AT");
    expect(decryptToken(stored.access, KEY)).toBe("AT");
    expect(decryptToken(stored.refresh, KEY)).toBe("RT");
    expect(stored.expiresAtMs).toBe(NOW + 86_400_000);
    expect(stored.refreshedAtMs).toBe(NOW);
    expect(stored).not.toHaveProperty("leaseId");
    expect(linkedAtMs).toBe(NOW);
    expect(refreshExpiresAtMs).toBe(NOW + REFRESH_VALID_MS);
    expect(REFRESH_VALID_MS).toBe(30 * 24 * 60 * 60_000);
  });

  it("미야 채널이 아닌 계정은 저장하지 않고 wrong_account로 보낸다", async () => {
    const { deps, linked } = callbackDeps({ getMe: async () => ({ channelId: "other", channelName: "x" }) });
    const url = await handleStreamerCallback(deps, { code: "c", state: HEX64 });
    expect(url).toBe(`${WEB}/chzzk?error=wrong_account`);
    expect(linked).toEqual([]);
  });

  it("모르는 state는 거절하고 코드 교환도 하지 않는다", async () => {
    const { deps, linked, exchanged } = callbackDeps();
    const url = await handleStreamerCallback(deps, { code: "c", state: "nope" });
    expect(url).toBe(`${WEB}/chzzk?error=link_failed`);
    expect(exchanged).toEqual([]);
    expect(linked).toEqual([]);
  });

  it("형식이 틀린 state는 consumeState를 부르지 않고 거절한다", async () => {
    let consumed = 0;
    const { deps } = callbackDeps({ consumeState: async () => { consumed++; return null; } });
    for (const bad of ["abc", HEX64.toUpperCase(), HEX64 + "0", "../x"]) {
      expect(await handleStreamerCallback(deps, { code: "c", state: bad })).toBe(`${WEB}/chzzk?error=link_failed`);
    }
    expect(consumed).toBe(0);
  });

  it("만료된 state는 거절한다", async () => {
    const { deps, exchanged } = callbackDeps({ consumeState: async () => ({ adminUid: "a", expiresAtMs: NOW }) });
    expect(await handleStreamerCallback(deps, { code: "c", state: HEX64 })).toBe(`${WEB}/chzzk?error=link_failed`);
    expect(exchanged).toEqual([]);
  });

  it("code나 state가 없으면 link_failed", async () => {
    const { deps } = callbackDeps();
    expect(await handleStreamerCallback(deps, { state: HEX64 })).toBe(`${WEB}/chzzk?error=link_failed`);
    expect(await handleStreamerCallback(deps, { code: "c" })).toBe(`${WEB}/chzzk?error=link_failed`);
  });

  it("교환이 실패하면 link_failed로 보내고 안전한 필드만 로그한다", async () => {
    const { deps, linked, logs } = callbackDeps({
      exchange: async () => { throw new ChzzkApiError(401, "secret-body"); },
    });
    const url = await handleStreamerCallback(deps, { code: "SECRETCODE", state: HEX64 });
    expect(url).toBe(`${WEB}/chzzk?error=link_failed`);
    expect(linked).toEqual([]);
    expect(logs).toEqual([["streamer link callback failed", { step: "exchange", name: "ChzzkApiError", status: 401 }]]);
    const dump = JSON.stringify(logs);
    expect(dump).not.toContain("SECRETCODE");
    expect(dump).not.toContain(HEX64);
    expect(dump).not.toContain("secret-body");
  });

  it("저장이 실패해도 link_failed", async () => {
    const { deps, logs } = callbackDeps({ saveLink: async () => { throw new Error("boom"); } });
    expect(await handleStreamerCallback(deps, { code: "c", state: HEX64 })).toBe(`${WEB}/chzzk?error=link_failed`);
    expect(logs[0][1]).toMatchObject({ step: "saveLink" });
  });
});

function refreshDeps(over: Partial<RefreshDeps> = {}) {
  const marked: { refreshedAtMs: number; refreshExpiresAtMs: number }[] = [];
  const errors: [string, Record<string, unknown>][] = [];
  const warns: [string, Record<string, unknown>][] = [];
  const deps: RefreshDeps = {
    forceRefresh: async () => true,
    markRefreshed: async (refreshedAtMs, refreshExpiresAtMs) => void marked.push({ refreshedAtMs, refreshExpiresAtMs }),
    now: () => NOW,
    log: { error: (m, f) => void errors.push([m, f]), warn: (m, f) => void warns.push([m, f]) },
    ...over,
  };
  return { deps, marked, errors, warns };
}

describe("refreshStreamer", () => {
  it("성공하면 syncStatus 시각을 갱신한다", async () => {
    const { deps, marked, errors } = refreshDeps();
    await refreshStreamer(deps);
    expect(marked).toEqual([{ refreshedAtMs: NOW, refreshExpiresAtMs: NOW + REFRESH_VALID_MS }]);
    expect(errors).toEqual([]);
  });

  it("정기 갱신이 실패하면 error 로그를 남기고 시각은 건드리지 않는다", async () => {
    const { deps, marked, errors } = refreshDeps({
      forceRefresh: async () => { throw new ChzzkApiError(400, "refresh-token-leak"); },
    });
    await refreshStreamer(deps);
    expect(marked).toEqual([]);
    expect(errors).toEqual([["streamer token refresh failed", { name: "ChzzkApiError", status: 400 }]]);
    expect(JSON.stringify(errors)).not.toContain("refresh-token-leak");
  });

  it("lease가 잡혀 건너뛰었으면 아무것도 기록하지 않고 warn만 남긴다", async () => {
    const { deps, marked, errors, warns } = refreshDeps({ forceRefresh: async () => false });
    await refreshStreamer(deps);
    expect(marked).toEqual([]);
    expect(errors).toEqual([]);
    expect(warns).toEqual([["refresh skipped: lease held", {}]]);
  });

  it("아직 연동 전이면 warn만 남긴다", async () => {
    const { deps, errors, warns, marked } = refreshDeps({
      forceRefresh: async () => { throw new StreamerNotLinkedError(); },
    });
    await refreshStreamer(deps);
    expect(errors).toEqual([]);
    expect(marked).toEqual([]);
    expect(warns).toHaveLength(1);
  });
});
