import { describe, it, expect } from "vitest";
import { findScheduleNear } from "../src/scheduleMatch.js";

const s = (startTime?: string, title = "t", date = "2026-12-09") => ({ date, startTime, title });

describe("findScheduleNear", () => {
  it("KST_편성표를_UTC_서버에서도_찾는다", () => {
    const now = Date.parse("2026-12-09T11:05:00Z"); // KST 20:05
    expect(findScheduleNear([s("20:00")], now)?.startTime).toBe("20:00");
  });

  it("60분_넘게_지난_편성표는_아니다", () => {
    const now = Date.parse("2026-12-09T12:01:00Z"); // KST 21:01
    expect(findScheduleNear([s("20:00")], now)).toBeNull();
  });

  it("30분_넘게_남은_편성표는_아니다", () => {
    const now = Date.parse("2026-12-09T10:29:00Z"); // KST 19:29
    expect(findScheduleNear([s("20:00")], now)).toBeNull();
  });

  it("시간_미정_편성표는_무시한다", () => {
    const now = Date.parse("2026-12-09T11:00:00Z");
    expect(findScheduleNear([s(undefined)], now)).toBeNull();
  });

  it("여럿이면_시작이_가장_가까운_것", () => {
    const now = Date.parse("2026-12-09T11:05:00Z"); // KST 20:05
    const r = findScheduleNear([s("19:30", "a"), s("20:10", "b"), s("20:30", "c")], now);
    expect(r?.title).toBe("b");
  });
});
