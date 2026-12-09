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
import { exchangeCode, getMe, refreshTokens } from "./chzzkOpen.js";
import { handleCallback, memberClaimInput, newMemberDoc, redeem, RedeemError, type RedeemDeps } from "./fanLogin.js";
import { toLiveState } from "./liveDoc.js";
import { handleStreamerCallback, LinkError, refreshStreamer, startStreamerLink as buildStreamerLink } from "./streamerLink.js";
import { firestoreStreamerDeps, forceRefresh, STREAMER_DOC_PATH } from "./streamerToken.js";
import type { LiveState } from "./liveState.js";
import { runPoll, type PollDeps } from "./poll.js";
import type { ScheduleDoc } from "./scheduleMatch.js";

initializeApp();

// 값은 functions/.env 에 둔다(functions/.env.example 참고).
const channelId = defineString("CHZZK_CHANNEL_ID");
const fanClientId = defineString("CHZZK_FAN_CLIENT_ID");
const fanClientSecret = defineSecret("CHZZK_FAN_CLIENT_SECRET");
const streamerClientId = defineString("CHZZK_STREAMER_CLIENT_ID");
const streamerClientSecret = defineSecret("CHZZK_STREAMER_CLIENT_SECRET");
const streamerRedirectUri = defineString("CHZZK_STREAMER_REDIRECT_URI");
const adminWebUrl = defineString("ADMIN_WEB_URL");
const tokenEncKey = defineSecret("TOKEN_ENC_KEY");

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
        saveTicket: async (ticket, chId, challenge, expiresAtMs) => {
          await db.doc(`loginTickets/${ticket}`).set({ channelId: chId, challenge, expiresAt: Timestamp.fromMillis(expiresAtMs) });
        },
        randomHex: () => randomBytes(32).toString("hex"),
        now: () => Date.now(),
        log: logger,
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
        return { channelId: snap.get("channelId") as string, challenge: snap.get("challenge") as string, expiresAtMs: (snap.get("expiresAt") as Timestamp).toMillis() };
      }),
    touchMember: (uid, chId) =>
      db.runTransaction(async (tx) => {
        const ref = db.doc(`members/${uid}`);
        const snap = await tx.get(ref);
        if (!snap.exists) {
          tx.set(ref, newMemberDoc(chId, Date.now()));
          return memberClaimInput({});
        }
        tx.update(ref, { lastSeenAt: Timestamp.now() });
        return memberClaimInput(snap.data()!);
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
    return { customToken: await redeem(deps, request.data?.ticket, request.data?.verifier) };
  } catch (e) {
    if (e instanceof RedeemError) throw new HttpsError(e.code, e.message);
    logger.error("redeemLoginTicket failed", { name: (e as Error).name });
    throw new HttpsError("internal", "login failed");
  }
});

// 관리자 웹에서 미야 치지직 계정 연동을 시작한다. 관리자(admins/{uid})만 부를 수 있다.
export const startStreamerLink = onCall({ region: "asia-northeast3" }, async (request) => {
  const db = getFirestore();
  try {
    const url = await buildStreamerLink(
      {
        isAdmin: async (uid) => (await db.doc(`admins/${uid}`).get()).exists,
        saveState: async (state, adminUid, expiresAtMs) => {
          await db.doc(`streamerLinkStates/${state}`).set({ adminUid, expiresAt: Timestamp.fromMillis(expiresAtMs) });
        },
        randomHex: () => randomBytes(32).toString("hex"),
        now: () => Date.now(),
        clientId: streamerClientId.value(),
        redirectUri: streamerRedirectUri.value(),
      },
      request.auth?.uid,
    );
    return { url };
  } catch (e) {
    if (e instanceof LinkError) throw new HttpsError(e.code, e.message);
    logger.error("startStreamerLink failed", { name: (e as Error).name });
    throw new HttpsError("internal", "link start failed");
  }
});

// 미야 연동 콜백. 치지직이 ?code&state로 부르면 토큰을 저장하고 관리자 웹으로 302 한다.
export const chzzkStreamerCallback = onRequest(
  { region: "asia-northeast3", secrets: [streamerClientSecret, tokenEncKey] },
  async (req, res) => {
    const db = getFirestore();
    const url = await handleStreamerCallback(
      {
        consumeState: (state) =>
          db.runTransaction(async (tx) => {
            const ref = db.doc(`streamerLinkStates/${state}`);
            const snap = await tx.get(ref);
            if (!snap.exists) return null;
            tx.delete(ref);
            return { adminUid: snap.get("adminUid") as string, expiresAtMs: (snap.get("expiresAt") as Timestamp).toMillis() };
          }),
        exchange: (code, state) =>
          exchangeCode({ clientId: streamerClientId.value(), clientSecret: streamerClientSecret.value(), code, state }),
        getMe,
        saveLink: async (stored, linkedAtMs, refreshExpiresAtMs) => {
          // 병합 없이 통째로 쓴다. 이전 연동의 lease가 남지 않게 하려는 것이다.
          const batch = db.batch();
          batch.set(db.doc(STREAMER_DOC_PATH), stored);
          batch.set(
            db.doc("syncStatus/streamer"),
            {
              linkedAt: Timestamp.fromMillis(linkedAtMs),
              refreshExpiresAt: Timestamp.fromMillis(refreshExpiresAtMs),
              linkedChannelOk: true,
            },
            { merge: true },
          );
          await batch.commit();
        },
        expectedChannelId: channelId.value(),
        key: tokenEncKey.value(),
        adminWebUrl: adminWebUrl.value(),
        now: () => Date.now(),
        log: logger,
      },
      req.query,
    );
    res.redirect(302, url);
  },
);

// 미야 토큰을 매일 갱신해 refresh 토큰의 30일 수명이 다하지 않게 한다.
export const refreshStreamerToken = onSchedule(
  {
    schedule: "every day 04:00",
    timeZone: "Asia/Seoul",
    region: "asia-northeast3",
    retryCount: 0,
    secrets: [streamerClientSecret, tokenEncKey],
  },
  async () => {
    const db = getFirestore();
    const deps = firestoreStreamerDeps(
      db,
      (refreshToken) =>
        refreshTokens({ clientId: streamerClientId.value(), clientSecret: streamerClientSecret.value(), refreshToken }),
      tokenEncKey.value(),
    );
    await refreshStreamer({
      forceRefresh: () => forceRefresh(deps),
      markRefreshed: async (refreshedAtMs, refreshExpiresAtMs) => {
        await db.doc("syncStatus/streamer").set(
          { refreshedAt: Timestamp.fromMillis(refreshedAtMs), refreshExpiresAt: Timestamp.fromMillis(refreshExpiresAtMs) },
          { merge: true },
        );
      },
      now: () => Date.now(),
      log: logger,
    });
  },
);
