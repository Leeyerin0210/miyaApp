import { describe, it, expect } from "vitest";
import {
  ChzzkApiError, exchangeCode, refreshTokens, getMe, listAll, toSubscriber, toFollower,
} from "../src/chzzkOpen.js";

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
const ok = (content: unknown) => ({ code: 200, message: null, content });

type Call = { url: string; init: any };
function fakeFetch(handler: (url: string, init: any, n: number) => Response | Promise<Response>) {
  const calls: Call[] = [];
  const impl = (async (input: any, init: any) => {
    calls.push({ url: String(input), init });
    return handler(String(input), init, calls.length - 1);
  }) as unknown as typeof fetch;
  return { impl, calls };
}
const items = (n: number) => Array.from({ length: n }, (_, i) => ({ i }));
const tokenBody = { accessToken: "AT", refreshToken: "RT", tokenType: "Bearer", expiresIn: "86400" };

describe("토큰 발급", () => {
  it("코드 교환 결과의 expiresIn 문자열을 만료 시각으로 바꾼다", async () => {
    const f = fakeFetch(() => json(ok(tokenBody)));
    const before = Date.now();
    const t = await exchangeCode({ clientId: "c", clientSecret: "s", code: "k", state: "st" }, f.impl);
    expect(t.accessToken).toBe("AT");
    expect(t.refreshToken).toBe("RT");
    expect(t.expiresAtMs).toBeGreaterThanOrEqual(before + 86_400_000);
    expect(t.expiresAtMs).toBeLessThanOrEqual(Date.now() + 86_400_000);
    expect(f.calls[0].url).toBe("https://openapi.chzzk.naver.com/auth/v1/token");
    expect(f.calls[0].init.method).toBe("POST");
    expect(JSON.parse(f.calls[0].init.body)).toEqual({
      grantType: "authorization_code", clientId: "c", clientSecret: "s", code: "k", state: "st",
    });
  });

  it("갱신은 refresh_token grant로 요청한다", async () => {
    const f = fakeFetch(() => json(ok(tokenBody)));
    await refreshTokens({ clientId: "c", clientSecret: "s", refreshToken: "old" }, f.impl);
    expect(JSON.parse(f.calls[0].init.body)).toEqual({
      grantType: "refresh_token", refreshToken: "old", clientId: "c", clientSecret: "s",
    });
  });

  it("expiresIn이 숫자 문자열이 아니면 던진다", async () => {
    const f = fakeFetch(() => json(ok({ ...tokenBody, expiresIn: "abc" })));
    await expect(refreshTokens({ clientId: "c", clientSecret: "s", refreshToken: "r" }, f.impl)).rejects.toThrow();
  });

  it("실패 오류 메시지에 비밀값이 들어가지 않는다", async () => {
    const f = fakeFetch(() => json({ code: 400, message: "bad" }, 400));
    const err = await exchangeCode({ clientId: "c", clientSecret: "SECRET", code: "CODE", state: "s" }, f.impl)
      .catch((e) => e);
    expect(err).toBeInstanceOf(ChzzkApiError);
    expect(err.status).toBe(400);
    expect(String(err.message)).not.toMatch(/SECRET|CODE/);
  });
});

describe("검증 보강", () => {
  it("expiresIn이 0 이하이면 던지고 숫자 타입은 받는다", async () => {
    for (const bad of ["0", "-5", 0, null, "", false]) {
      const f = fakeFetch(() => json(ok({ ...tokenBody, expiresIn: bad })));
      await expect(refreshTokens({ clientId: "c", clientSecret: "s", refreshToken: "r" }, f.impl)).rejects.toThrow();
    }
    const f = fakeFetch(() => json(ok({ ...tokenBody, expiresIn: 60 })));
    const t = await refreshTokens({ clientId: "c", clientSecret: "s", refreshToken: "r" }, f.impl);
    expect(t.expiresAtMs).toBeGreaterThan(Date.now());
  });

  it("toSubscriber는 month가 null/빈 문자열/false/없음/음수면 던진다", () => {
    for (const month of [null, "", false, undefined, -1, "abc"]) {
      expect(() => toSubscriber({ channelId: "a", month, tierNo: 1 })).toThrow();
    }
    expect(toSubscriber({ channelId: "a", month: "5", tierNo: 1 }).month).toBe(5);
    expect(toSubscriber({ channelId: "a", month: 0, tierNo: 1 }).month).toBe(0);
  });

  it("toFollower는 createdDate가 없거나 비면 던진다", () => {
    expect(() => toFollower({ channelId: "a" })).toThrow();
    expect(() => toFollower({ channelId: "a", createdDate: "" })).toThrow();
  });

  it("HTTP 200이어도 본문 code가 200이 아니면 BODY_*로 던진다", async () => {
    const f = fakeFetch(() => json({ code: 4001, message: "x", content: null }, 200));
    const err = await getMe("TOK", f.impl).catch((e) => e);
    expect(err).toBeInstanceOf(ChzzkApiError);
    expect(err.code).toBe("BODY_4001");
  });
});

describe("getMe", () => {
  it("채널 ID와 이름을 돌려주고 Bearer 토큰을 싣는다", async () => {
    const f = fakeFetch(() => json(ok({ channelId: "ch1", channelName: "이름" })));
    expect(await getMe("TOK", f.impl)).toEqual({ channelId: "ch1", channelName: "이름" });
    expect(f.calls[0].url).toBe("https://openapi.chzzk.naver.com/open/v1/users/me");
    expect(f.calls[0].init.headers.Authorization).toBe("Bearer TOK");
  });

  it("401은 INVALID_TOKEN으로 던진다", async () => {
    const f = fakeFetch(() => json({ code: 401, message: "x" }, 401));
    const err = await getMe("TOK", f.impl).catch((e) => e);
    expect(err).toBeInstanceOf(ChzzkApiError);
    expect(err.status).toBe(401);
    expect(err.code).toBe("INVALID_TOKEN");
  });

  it("channelId가 없으면 던진다", async () => {
    const f = fakeFetch(() => json(ok({ channelName: "이름" })));
    await expect(getMe("TOK", f.impl)).rejects.toThrow();
  });
});

describe("listAll", () => {
  const P = "/open/v1/channels/subscribers" as const;

  it("구독자 목록을 50개씩 넘기다 50 미만에서 멈춘다", async () => {
    const sizes = [50, 50, 7];
    const f = fakeFetch((_u, _i, n) => json(ok({ data: items(sizes[n]) })));
    const all = await listAll(P, "TOK", (r) => r, f.impl);
    expect(all).toHaveLength(107);
    expect(f.calls).toHaveLength(3);
    expect(f.calls.map((c) => new URL(c.url).searchParams.get("page"))).toEqual(["0", "1", "2"]);
    expect(new URL(f.calls[0].url).searchParams.get("size")).toBe("50");
    expect(new URL(f.calls[0].url).pathname).toBe(P);
  });

  it("요청에 Authorization: Bearer 토큰을 싣는다", async () => {
    const f = fakeFetch(() => json(ok({ data: [] })));
    await listAll(P, "TOK", (r) => r, f.impl);
    expect(f.calls[0].init.headers.Authorization).toBe("Bearer TOK");
  });

  it("중간 페이지가 실패하면 부분 결과 없이 던진다", async () => {
    const f = fakeFetch((_u, _i, n) => (n === 0 ? json(ok({ data: items(50) })) : json({ code: 500 }, 500)));
    const err = await listAll(P, "TOK", (r) => r, f.impl).catch((e) => e);
    expect(err).toBeInstanceOf(ChzzkApiError);
    expect(err.status).toBe(500);
  });

  it("maxPages를 넘으면 던진다", async () => {
    const f = fakeFetch(() => json(ok({ data: items(50) })));
    await expect(listAll(P, "TOK", (r) => r, f.impl, 3)).rejects.toThrow(/maxPages/);
    expect(f.calls).toHaveLength(3);
  });

  it("401은 INVALID_TOKEN으로 던진다", async () => {
    const f = fakeFetch(() => json({ code: 401 }, 401));
    const err = await listAll(P, "TOK", (r) => r, f.impl).catch((e) => e);
    expect(err.code).toBe("INVALID_TOKEN");
  });

  it("data 배열이 없는 응답이면 던진다", async () => {
    const f = fakeFetch(() => json(ok({ nope: 1 })));
    await expect(listAll(P, "TOK", (r) => r, f.impl)).rejects.toThrow();
  });

  it("map이 던지면 그대로 던진다", async () => {
    const f = fakeFetch(() => json(ok({ data: [{ channelName: "x", month: 1, tierNo: 1 }] })));
    await expect(listAll(P, "TOK", toSubscriber, f.impl)).rejects.toThrow();
  });
});

describe("매퍼", () => {
  it("toSubscriber는 channelName을 버린다", () => {
    expect(toSubscriber({ channelId: "a", channelName: "n", month: 3, tierNo: 2, createdDate: "d" }))
      .toEqual({ channelId: "a", month: 3, tierNo: 2 });
  });
  it("toSubscriber는 tierNo가 없으면 null", () => {
    expect(toSubscriber({ channelId: "a", month: 3 })).toEqual({ channelId: "a", month: 3, tierNo: null });
  });
  it("toFollower는 channelName을 버린다", () => {
    expect(toFollower({ channelId: "a", channelName: "n", createdDate: "2026-01-01 00:00:00" }))
      .toEqual({ channelId: "a", createdDate: "2026-01-01 00:00:00" });
  });
  it("channelId가 없으면 던진다", () => {
    expect(() => toSubscriber({ month: 1 })).toThrow();
    expect(() => toFollower({ createdDate: "d" })).toThrow();
    expect(() => toFollower({ channelId: "", createdDate: "d" })).toThrow();
  });
});
