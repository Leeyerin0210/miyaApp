import { describe, it, expect } from "vitest";
import { Timestamp } from "firebase-admin/firestore";
import { toLiveState } from "../src/liveDoc.js";
import { decide } from "../src/liveState.js";

const t = Date.UTC(2026, 11, 9, 11, 0, 0);

describe("toLiveState", () => {
  it("OPEN_문서를_그대로_읽는다", () => {
    const s = toLiveState({
      status: "OPEN",
      liveTitle: "제목",
      openedAt: Timestamp.fromMillis(t - 60_000),
      lastNotifiedAt: Timestamp.fromMillis(t - 60_000),
      checkedAt: Timestamp.fromMillis(t),
    });
    expect(s).toEqual({ status: "OPEN", liveTitle: "제목", openedAt: t - 60_000, lastNotifiedAt: t - 60_000, checkedAt: t });
  });

  it("CLOSE_문서를_그대로_읽는다", () => {
    const s = toLiveState({ status: "CLOSE", liveTitle: "", openedAt: null, lastNotifiedAt: null, checkedAt: Timestamp.fromMillis(t) });
    expect(s?.status).toBe("CLOSE");
    expect(s?.openedAt).toBeNull();
  });

  it("문서가_없으면_null이다", () => {
    expect(toLiveState(undefined)).toBeNull();
  });

  it.each(["open", "CLOSED", "", "LIVE"])("알_수_없는_status(%s)는_null이다", (status) => {
    expect(toLiveState({ status, liveTitle: "", checkedAt: Timestamp.fromMillis(t) })).toBeNull();
  });

  it("status가_빠지면_null이다", () => {
    expect(toLiveState({ liveTitle: "" })).toBeNull();
  });

  it("오타난_status로_방송_중_조회가_와도_알리지_않는다", () => {
    const prev = toLiveState({ status: "CLOESE", checkedAt: Timestamp.fromMillis(t - 60_000) });
    const d = decide(prev, { ok: true, status: "OPEN", liveTitle: "방송" }, t);
    expect(d.notify).toBe(false);
    expect(d.next?.status).toBe("OPEN");
  });
});
