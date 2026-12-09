import { describe, it, expect } from "vitest";
import { runPoll, type PollDeps } from "../src/poll.js";
import type { FetchResult, LiveState } from "../src/liveState.js";
import type { ScheduleDoc } from "../src/scheduleMatch.js";

const NOW = Date.parse("2026-12-09T11:05:00Z"); // KST 20:05

const closed: LiveState = {
  status: "CLOSE",
  liveTitle: "",
  openedAt: null,
  lastNotifiedAt: null,
  checkedAt: NOW - 60_000,
};

function makeDeps(over: {
  prev?: LiveState | null;
  fetched?: FetchResult;
  schedules?: ScheduleDoc[];
  sendError?: Error;
  scheduleError?: Error;
}) {
  const logs: { level: string; msg: string; data?: object }[] = [];
  const writes: LiveState[] = [];
  const sent: Record<string, string>[] = [];
  const notified: number[] = [];
  const deps: PollDeps = {
    fetchStatus: async () => over.fetched ?? { ok: true, status: "OPEN", liveTitle: "오늘의 방송" },
    runTransaction: async (fn) => fn(over.prev === undefined ? closed : over.prev, (s) => writes.push(s)),
    markNotified: async (at) => {
      notified.push(at);
    },
    loadSchedulesAround: async () => {
      if (over.scheduleError) throw over.scheduleError;
      return over.schedules ?? [];
    },
    log: {
      info: (msg, data) => logs.push({ level: "info", msg, data }),
      warn: (msg, data) => logs.push({ level: "warn", msg, data }),
      error: (msg, data) => logs.push({ level: "error", msg, data }),
    },
    send: async (payload) => {
      if (over.sendError) throw over.sendError;
      sent.push(payload);
    },
    now: () => NOW,
  };
  return { deps, writes, sent, notified, logs };
}

describe("runPoll", () => {
  it("켜지면_한_번_보내고_lastNotifiedAt을_쓴다", async () => {
    const { deps, writes, sent, notified } = makeDeps({});
    expect(await runPoll(deps)).toBe("notified");
    expect(sent).toEqual([
      {
        type: "live_start",
        liveKey: String(NOW),
        scheduled: "false",
        title: "오늘의 방송",
        openedAt: String(NOW),
      },
    ]);
    // 트랜잭션에서는 옛 lastNotifiedAt으로 쓰고, 전송 성공 뒤에야 갱신한다.
    expect(writes).toHaveLength(1);
    expect(writes[0].status).toBe("OPEN");
    expect(writes[0].lastNotifiedAt).toBeNull();
    expect(notified).toEqual([NOW]);
  });

  it("편성표_근처면_scheduled_true와_편성표_제목", async () => {
    const { deps, sent } = makeDeps({
      schedules: [{ date: "2026-12-09", startTime: "20:00", title: "저녁 게임" }],
    });
    await runPoll(deps);
    expect(sent[0].scheduled).toBe("true");
    expect(sent[0].title).toBe("저녁 게임");
  });

  it("제목이_비면_기본_제목을_쓴다", async () => {
    const { deps, sent } = makeDeps({ fetched: { ok: true, status: "OPEN", liveTitle: "" } });
    await runPoll(deps);
    expect(sent[0].title).toBe("미야 방송");
  });

  it("전송이_실패하면_lastNotifiedAt을_쓰지_않고_예외를_다시_던진다", async () => {
    const { deps, writes, notified } = makeDeps({ sendError: new Error("fcm down") });
    await expect(runPoll(deps)).rejects.toThrow("fcm down");
    expect(writes).toHaveLength(1);
    expect(writes[0].status).toBe("OPEN");
    expect(writes[0].lastNotifiedAt).toBeNull();
    expect(notified).toEqual([]);
  });

  it("이전_lastNotifiedAt이_있으면_전송_전에는_그_값을_보존한다", async () => {
    const old = NOW - 3 * 60 * 60_000;
    const { deps, writes } = makeDeps({
      prev: { ...closed, lastNotifiedAt: old },
      sendError: new Error("x"),
    });
    await expect(runPoll(deps)).rejects.toThrow();
    expect(writes[0].lastNotifiedAt).toBe(old);
  });

  it("조회_실패면_아무것도_쓰지_않는다", async () => {
    const { deps, writes, sent } = makeDeps({ fetched: { ok: false, reason: "http 500" } });
    expect(await runPoll(deps)).toBe("skipped");
    expect(writes).toHaveLength(0);
    expect(sent).toHaveLength(0);
  });

  it("알릴_일이_없으면_상태만_쓰고_updated", async () => {
    const { deps, writes, sent } = makeDeps({ fetched: { ok: true, status: "CLOSE", liveTitle: "" } });
    expect(await runPoll(deps)).toBe("updated");
    expect(writes).toHaveLength(1);
    expect(sent).toHaveLength(0);
  });

  it("문서가_없던_첫_실행은_상태만_기록하고_보내지_않는다", async () => {
    const { deps, writes, sent } = makeDeps({ prev: null });
    expect(await runPoll(deps)).toBe("updated");
    expect(writes[0].status).toBe("OPEN");
    expect(sent).toHaveLength(0);
  });

  it("조회_실패는_이유와_함께_warn으로_남긴다", async () => {
    const { deps, logs } = makeDeps({ fetched: { ok: false, reason: "HTTP 500" } });
    await runPoll(deps);
    expect(logs).toContainEqual({ level: "warn", msg: "chzzk fetch failed", data: { reason: "HTTP 500" } });
  });

  it("편성표_조회가_throw해도_warn을_남기고_scheduled_false로_보낸다", async () => {
    const { deps, sent, logs } = makeDeps({ scheduleError: new Error("firestore down") });
    expect(await runPoll(deps)).toBe("notified");
    expect(sent[0].scheduled).toBe("false");
    expect(logs.some((l) => l.level === "warn" && l.msg === "schedule load failed")).toBe(true);
  });

  it("알림을_보내면_liveKey와_함께_info로_남긴다", async () => {
    const { deps, logs } = makeDeps({});
    await runPoll(deps);
    expect(logs).toContainEqual({ level: "info", msg: "live start notified", data: { liveKey: String(NOW) } });
  });

  it("전송_실패는_error로_남기고_다시_던진다", async () => {
    const { deps, logs } = makeDeps({ sendError: new Error("fcm down") });
    await expect(runPoll(deps)).rejects.toThrow("fcm down");
    expect(logs.some((l) => l.level === "error" && l.msg === "live start send failed")).toBe(true);
  });
});
