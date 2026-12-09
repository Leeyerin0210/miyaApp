import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore, Timestamp } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { logger } from "firebase-functions";
import { randomBytes } from "node:crypto";
import { defineSecret, defineString } from "firebase-functions/params";
import { HttpsError, onCall, onRequest } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { fetchLiveStatus } from "./chzzk.js";
import { exchangeCode, getMe } from "./chzzkOpen.js";
import { handleCallback, redeem, RedeemError, type RedeemDeps } from "./fanLogin.js";
import { toLiveState } from "./liveDoc.js";
import type { LiveState } from "./liveState.js";
import { runPoll, type PollDeps } from "./poll.js";
import type { ScheduleDoc } from "./scheduleMatch.js";

initializeApp();

// 값은 functions/.env 에 둔다(functions/.env.example 참고).
const channelId = defineString("CHZZK_CHANNEL_ID");
const fanClientId = defineString("CHZZK_FAN_CLIENT_ID");
const fanClientSecret = defineSecret("CHZZK_FAN_CLIENT_SECRET");

const TOPIC = "miya_live";
const DAY_MS = 24 * 60 * 60_000;
const KST_OFFSET_MS = 9 * 60 * 60_000;

const ts = (ms: number | null) => (ms === null ? null : Timestamp.fromMillis(ms));

function toData(s: LiveState) {
  return {
    status: s.status,
    liveTitle: s.liveTitle,
    openedAt: ts(s.openedAt),
    lastNotifiedAt: ts(s.lastNotifiedAt),
    checkedAt: ts(s.checkedAt),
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
          const prev = toLiveState(snap.data());
          if (snap.exists && prev === null) logger.warn("liveStatus/miya status를 알 수 없어 첫 조회처럼 다룬다");
          return fn(prev, (s) => tx.set(ref, toData(s)));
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

// 치지직 로그인 콜백. 치지직이 ?code&state로 부르면 티켓을 만들어 앱 딥링크로 302 한다.
export const chzzkAuthCallback = onRequest(
  { region: "asia-northeast3", secrets: [fanClientSecret] },
  async (req, res) => {
    const db = getFirestore();
    const url = await handleCallback(
      {
        exchange: (code, state) =>
          exchangeCode({ clientId: fanClientId.value(), clientSecret: fanClientSecret.value(), code, state }),
        getMe,
        saveTicket: async (ticket, chId, expiresAtMs) => {
          await db.doc(`loginTickets/${ticket}`).set({ channelId: chId, expiresAt: Timestamp.fromMillis(expiresAtMs) });
        },
        randomHex: () => randomBytes(32).toString("hex"),
        now: () => Date.now(),
      },
      req.query,
    );
    res.redirect(302, url);
  },
);

// 티켓을 커스텀 토큰으로 바꾼다. 티켓은 읽는 즉시 같은 트랜잭션에서 지워진다.
export const redeemLoginTicket = onCall({ region: "asia-northeast3" }, async (request) => {
  const db = getFirestore();
  const auth = getAuth();
  const deps: RedeemDeps = {
    consumeTicket: (ticket) =>
      db.runTransaction(async (tx) => {
        const ref = db.doc(`loginTickets/${ticket}`);
        const snap = await tx.get(ref);
        if (!snap.exists) return null;
        tx.delete(ref);
        return { channelId: snap.get("channelId") as string, expiresAtMs: (snap.get("expiresAt") as Timestamp).toMillis() };
      }),
    touchMember: (uid, chId) =>
      db.runTransaction(async (tx) => {
        const ref = db.doc(`members/${uid}`);
        const snap = await tx.get(ref);
        const nowTs = Timestamp.now();
        if (!snap.exists) {
          tx.set(ref, {
            channelId: chId, subscribed: false, subMonth: 0, tier: null, followDate: null, syncedAt: null,
            grantedSubMonth: null, grantedUntil: null, grantNote: null, createdAt: nowTs, lastSeenAt: nowTs,
          });
          return { subMonth: 0, grantedSubMonth: null, grantedUntilMs: null };
        }
        tx.update(ref, { lastSeenAt: nowTs });
        return {
          subMonth: (snap.get("subMonth") as number | undefined) ?? 0,
          grantedSubMonth: (snap.get("grantedSubMonth") as number | null | undefined) ?? null,
          grantedUntilMs: (snap.get("grantedUntil") as Timestamp | null | undefined)?.toMillis() ?? null,
        };
      }),
    auth: {
      getUser: (uid) => auth.getUser(uid),
      createUser: (uid) => auth.createUser({ uid }),
      setCustomUserClaims: (uid, claims) => auth.setCustomUserClaims(uid, claims),
      createCustomToken: (uid) => auth.createCustomToken(uid),
    },
    now: () => Date.now(),
  };
  try {
    return { customToken: await redeem(deps, request.data?.ticket) };
  } catch (e) {
    if (e instanceof RedeemError) throw new HttpsError(e.code, e.message);
    logger.error("redeemLoginTicket failed", { name: (e as Error).name });
    throw new HttpsError("internal", "login failed");
  }
});
