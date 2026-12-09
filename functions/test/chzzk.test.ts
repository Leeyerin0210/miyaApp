import { describe, it, expect } from "vitest";
import { fetchLiveStatus } from "../src/chzzk.js";

const ID = "0954dd30ea5bb7e75a551b876f9de917";
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
// 2026-12-09 실측 모양(방송 꺼짐)을 줄인 채널 응답 픽스처.
const channel = (openLive: unknown) => ({ code: 200, message: null, content: { channelId: ID, openLive } });

function fakeFetch(handler: (url: string) => Response | Promise<Response>) {
  const urls: string[] = [];
  const impl = (async (input: any) => {
    const url = String(input);
    urls.push(url);
    return handler(url);
  }) as unknown as typeof fetch;
  return { impl, urls };
}

describe("fetchLiveStatus", () => {
  // live-status의 liveTitle 필드는 켜진 상태를 실측하지 못해 공개 라이브러리 기준 픽스처를 쓴다.
  it("openLive_true면_OPEN과_제목(공개_라이브러리_기준_픽스처)", async () => {
    const f = fakeFetch((u) =>
      u.includes("/live-status") ? json({ code: 200, content: { liveTitle: "오늘의 방송" } }) : json(channel(true)));
    expect(await fetchLiveStatus(ID, f.impl)).toEqual({ ok: true, status: "OPEN", liveTitle: "오늘의 방송" });
  });

  it("openLive_false면_CLOSE", async () => {
    const f = fakeFetch(() => json(channel(false)));
    expect(await fetchLiveStatus(ID, f.impl)).toEqual({ ok: true, status: "CLOSE", liveTitle: "" });
    expect(f.urls).toHaveLength(1);
  });

  it("제목_조회가_실패해도_OPEN", async () => {
    for (const r of [() => json({}, 500), () => json({ code: 200, message: null, content: null })]) {
      const f = fakeFetch((u) => (u.includes("/live-status") ? r() : json(channel(true))));
      expect(await fetchLiveStatus(ID, f.impl)).toEqual({ ok: true, status: "OPEN", liveTitle: "" });
    }
    const thrown = fakeFetch((u) => {
      if (u.includes("/live-status")) throw new Error("boom");
      return json(channel(true));
    });
    expect(await fetchLiveStatus(ID, thrown.impl)).toEqual({ ok: true, status: "OPEN", liveTitle: "" });
  });

  it("HTTP_오류면_ok_false", async () => {
    const r = await fetchLiveStatus(ID, fakeFetch(() => json({}, 500)).impl);
    expect(r.ok).toBe(false);
  });

  it("body의_code가_200이_아니면_ok_false", async () => {
    const r = await fetchLiveStatus(ID, fakeFetch(() => json({ code: 404, content: null })).impl);
    expect(r.ok).toBe(false);
  });

  it("형식이_다르면_ok_false", async () => {
    expect((await fetchLiveStatus(ID, fakeFetch(() => json({ code: 200, content: null })).impl)).ok).toBe(false);
    expect((await fetchLiveStatus(ID, fakeFetch(() => json(channel("true"))).impl)).ok).toBe(false);
  });

  it("네트워크_예외면_ok_false", async () => {
    const impl = (async () => { throw new Error("network down"); }) as unknown as typeof fetch;
    expect(await fetchLiveStatus(ID, impl)).toEqual({ ok: false, reason: expect.stringContaining("network down") });
  });
});
