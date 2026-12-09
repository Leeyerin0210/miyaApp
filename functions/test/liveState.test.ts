import { describe, it, expect } from "vitest";
import { decide, LiveState, FetchResult } from "../src/liveState.js";

const MIN = 60_000;
const t = Date.UTC(2026, 11, 9, 11, 0, 0);
const open: FetchResult = { ok: true, status: "OPEN", liveTitle: "방송 제목" };
const close: FetchResult = { ok: true, status: "CLOSE", liveTitle: "" };

function state(p: Partial<LiveState>): LiveState {
  return { status: "CLOSE", liveTitle: "", openedAt: null, lastNotifiedAt: null, checkedAt: t - MIN, ...p };
}

describe("decide", () => {
  it("첫_조회가_OPEN이면_알리지_않는다", () => {
    const d = decide(null, open, t);
    expect(d.notify).toBe(false);
    expect(d.next?.status).toBe("OPEN");
    expect(d.next?.openedAt).toBe(t);
    expect(d.next?.lastNotifiedAt).toBeNull();
  });

  it("CLOSE에서_OPEN이면_알린다", () => {
    const d = decide(state({}), open, t);
    expect(d.notify).toBe(true);
    expect(d.next?.openedAt).toBe(t);
    expect(d.next?.lastNotifiedAt).toBe(t);
    expect(d.next?.liveTitle).toBe("방송 제목");
  });

  it("30분_안에_다시_켜지면_알리지_않는다", () => {
    const d = decide(state({ lastNotifiedAt: t - 29 * MIN }), open, t);
    expect(d.notify).toBe(false);
    expect(d.next?.status).toBe("OPEN");
    expect(d.next?.lastNotifiedAt).toBe(t - 29 * MIN);
  });

  it("30분_지나_다시_켜지면_알린다", () => {
    const d = decide(state({ lastNotifiedAt: t - 31 * MIN }), open, t);
    expect(d.notify).toBe(true);
  });

  it("OPEN에서_CLOSE면_상태만_바꾼다", () => {
    const d = decide(state({ status: "OPEN", openedAt: t - 5 * MIN, liveTitle: "x" }), close, t);
    expect(d.notify).toBe(false);
    expect(d.next?.status).toBe("CLOSE");
    expect(d.next?.openedAt).toBeNull();
    expect(d.next?.liveTitle).toBe("");
  });

  it("같은_상태면_checkedAt만_바꾼다", () => {
    const prev = state({ status: "OPEN", openedAt: t - 5 * MIN, liveTitle: "방송 제목" });
    const d = decide(prev, open, t);
    expect(d.notify).toBe(false);
    expect(d.next?.checkedAt).toBe(t);
    expect(d.next?.openedAt).toBe(t - 5 * MIN);
  });

  it("오류_응답은_상태를_바꾸지_않는다", () => {
    expect(decide(state({}), { ok: false, reason: "http 500" }, t)).toEqual({ next: null, notify: false });
  });
});
