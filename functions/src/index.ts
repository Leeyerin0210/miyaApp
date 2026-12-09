import { initializeApp } from "firebase-admin/app";
import { getFirestore, Timestamp, type DocumentData } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { logger } from "firebase-functions";
import { defineString } from "firebase-functions/params";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { fetchLiveStatus } from "./chzzk.js";
import type { LiveState } from "./liveState.js";
import { runPoll, type PollDeps } from "./poll.js";
import type { ScheduleDoc } from "./scheduleMatch.js";

initializeApp();

// 값은 functions/.env 에 둔다(functions/.env.example 참고).
const channelId = defineString("CHZZK_CHANNEL_ID");

const TOPIC = "miya_live";
const DAY_MS = 24 * 60 * 60_000;
const KST_OFFSET_MS = 9 * 60 * 60_000;

const ts = (ms: number | null) => (ms === null ? null : Timestamp.fromMillis(ms));
const ms = (t: unknown): number | null => (t instanceof Timestamp ? t.toMillis() : null);

function toData(s: LiveState) {
  return {
    status: s.status,
    liveTitle: s.liveTitle,
    openedAt: ts(s.openedAt),
    lastNotifiedAt: ts(s.lastNotifiedAt),
    checkedAt: ts(s.checkedAt),
  };
}

function fromData(d: DocumentData): LiveState {
  return {
    status: d.status === "OPEN" ? "OPEN" : "CLOSE",
    liveTitle: typeof d.liveTitle === "string" ? d.liveTitle : "",
    openedAt: ms(d.openedAt),
    lastNotifiedAt: ms(d.lastNotifiedAt),
    checkedAt: ms(d.checkedAt) ?? 0,
  };
}

// 서버는 UTC이므로 KST 날짜 문자열("yyyy-MM-dd")을 직접 만든다.
const kstDate = (epochMs: number) => new Date(epochMs + KST_OFFSET_MS).toISOString().slice(0, 10);

export const pollChzzkLive = onSchedule(
  {
    schedule: "every 1 minutes",
    timeZone: "Asia/Seoul",
    region: "asia-northeast3",
    retryCount: 0,
  },
  async () => {
    const db = getFirestore();
    const ref = db.doc("liveStatus/miya");

    const deps: PollDeps = {
      fetchStatus: () => fetchLiveStatus(channelId.value()),
      runTransaction: (fn) =>
        db.runTransaction(async (tx) => {
          const snap = await tx.get(ref);
          return fn(snap.exists ? fromData(snap.data()!) : null, (s) => tx.set(ref, toData(s)));
        }),
      markNotified: async (at) => {
        await ref.update({ lastNotifiedAt: Timestamp.fromMillis(at) });
      },
      loadSchedulesAround: async (nowMs) => {
        const snap = await db
          .collection("schedules")
          .where("date", ">=", kstDate(nowMs - DAY_MS))
          .where("date", "<=", kstDate(nowMs + DAY_MS))
          .get();
        return snap.docs.map((d) => d.data() as ScheduleDoc);
      },
      send: async (data) => {
        await getMessaging().send({
          topic: TOPIC,
          data,
          android: { priority: "high", ttl: 600_000 },
        });
      },
      now: () => Date.now(),
      log: logger,
    };

    const outcome = await runPoll(deps);
    if (outcome !== "notified") logger.debug("poll finished", { outcome });
  },
);
