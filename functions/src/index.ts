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
import { exchangeCode, getMe, listAll, refreshTokens, toFollower, toSubscriber } from "./chzzkOpen.js";
import { handleCallback, memberClaimInput, newMemberDoc, redeem, RedeemError, type RedeemDeps } from "./fanLogin.js";
import { toLiveState } from "./liveDoc.js";
import { handleStreamerCallback, LinkError, refreshStreamer, startStreamerLink as buildStreamerLink } from "./streamerLink.js";
import { firestoreStreamerDeps, forceRefresh, getStreamerAccessToken, StreamerNotLinkedError, StreamerTokenBusyError, STREAMER_DOC_PATH } from "./streamerToken.js";
import {
  deleteMyData as runDeleteMyData, grantSubMonth as runGrantSubMonth, MemberError, refreshNow as runRefreshNow,
  runFollowerSync, runSubscriberSync,
  type SubscriberFields, type SyncStatus,
} from "./memberSync.js";
import type { MemberSnapshot } from "./subscription.js";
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
    saveClaim: async (uid, claim) => {
      await db.doc(`members/${uid}`).update({ claim });
    },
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

// ---- 구독자·팔로워 동기화, 지금 확인, 운영자 권한, 기록 지우기 ----

const BATCH_LIMIT = 500;

function memberSnapshot(uid: string, d: FirebaseFirestore.DocumentData): MemberSnapshot {
  return {
    uid,
    channelId: d.channelId as string,
    subscribed: d.subscribed === true,
    tier: (d.tier as number | null | undefined) ?? null,
    followDate: (d.followDate as string | null | undefined) ?? null,
    claim: (d.claim as number | null | undefined) ?? null,
    ...memberClaimInput(d),
  };
}

async function readAllMembers(): Promise<MemberSnapshot[]> {
  const snap = await getFirestore().collection("members").get();
  return snap.docs.map((d) => memberSnapshot(d.id, d.data()));
}

async function readSyncStatus(): Promise<SyncStatus> {
  const d = (await getFirestore().doc("syncStatus/streamer").get()).data();
  return {
    lastSubscriberSyncAt: (d?.lastSubscriberSyncAt as Timestamp | undefined)?.toMillis() ?? null,
    lastFollowerSyncAt: (d?.lastFollowerSyncAt as Timestamp | undefined)?.toMillis() ?? null,
  };
}

async function writeSyncStatus(patch: Partial<SyncStatus>): Promise<void> {
  const data: Record<string, Timestamp> = {};
  if (patch.lastRefreshAttemptAt != null) data.lastRefreshAttemptAt = Timestamp.fromMillis(patch.lastRefreshAttemptAt);
  if (patch.lastSubscriberSyncAt != null) data.lastSubscriberSyncAt = Timestamp.fromMillis(patch.lastSubscriberSyncAt);
  if (patch.lastFollowerSyncAt != null) data.lastFollowerSyncAt = Timestamp.fromMillis(patch.lastFollowerSyncAt);
  await getFirestore().doc("syncStatus/streamer").set(data, { merge: true });
}

/** update()를 500건씩 배치로 묶어 쓴다. */
async function batchUpdate(items: Array<{ uid: string; data: Record<string, unknown> }>): Promise<void> {
  const db = getFirestore();
  for (let i = 0; i < items.length; i += BATCH_LIMIT) {
    const batch = db.batch();
    for (const it of items.slice(i, i + BATCH_LIMIT)) batch.update(db.doc(`members/${it.uid}`), it.data);
    await batch.commit();
  }
}

function tokenDeps() {
  return firestoreStreamerDeps(
    getFirestore(),
    (refreshToken) =>
      refreshTokens({ clientId: streamerClientId.value(), clientSecret: streamerClientSecret.value(), refreshToken }),
    tokenEncKey.value(),
  );
}

function subscriberSyncDeps() {
  const tokens = tokenDeps();
  return {
    getAccessToken: () => getStreamerAccessToken(tokens),
    listSubscribers: (token: string) => listAll("/open/v1/channels/subscribers", token, toSubscriber),
    readMembers: readAllMembers,
    writeMembers: (items: Array<{ uid: string; fields: SubscriberFields }>) =>
      batchUpdate(
        items.map(({ uid, fields: { syncedAtMs, ...rest } }) => ({
          uid,
          data: { ...rest, syncedAt: Timestamp.fromMillis(syncedAtMs) },
        })),
      ),
    setClaims: (uid: string, claims: { subMonth: number }) => getAuth().setCustomUserClaims(uid, claims),
    readStatus: readSyncStatus,
    writeStatus: writeSyncStatus,
    now: () => Date.now(),
    log: logger,
  };
}

/** 스케줄은 재시도 폭주를 피하려고 던지지 않는다. 토큰 문제와 목록 실패는 로그만 남긴다. */
function logSyncFailure(what: string, e: unknown) {
  if (e instanceof StreamerNotLinkedError || e instanceof StreamerTokenBusyError) {
    logger.warn(`${what} skipped`, { step: what, name: (e as Error).name });
  } else {
    logger.error(`${what} failed`, { step: what, name: (e as Error)?.name });
  }
}

export const syncSubscribers = onSchedule(
  {
    schedule: "every 30 minutes",
    timeZone: "Asia/Seoul",
    region: "asia-northeast3",
    retryCount: 0,
    secrets: [streamerClientSecret, tokenEncKey],
  },
  async () => {
    try {
      await writeSyncStatus({ lastRefreshAttemptAt: Date.now() }); // 지금 확인의 전체 제한이 이 실행도 세게 한다
      await runSubscriberSync(subscriberSyncDeps());
    } catch (e) {
      logSyncFailure("syncSubscribers", e);
    }
  },
);

export const syncFollowers = onSchedule(
  {
    schedule: "every day 05:00",
    timeZone: "Asia/Seoul",
    region: "asia-northeast3",
    retryCount: 0,
    secrets: [streamerClientSecret, tokenEncKey],
  },
  async () => {
    try {
      const tokens = tokenDeps();
      await runFollowerSync({
        getAccessToken: () => getStreamerAccessToken(tokens),
        listFollowers: (token) => listAll("/open/v1/channels/followers", token, toFollower),
        readMembers: readAllMembers,
        writeFollowDates: (items) => batchUpdate(items.map((u) => ({ uid: u.uid, data: { followDate: u.followDate } }))),
        readStatus: readSyncStatus,
        writeStatus: writeSyncStatus,
        now: () => Date.now(),
        log: logger,
      });
    } catch (e) {
      logSyncFailure("syncFollowers", e);
    }
  },
);

function toHttpsError(e: unknown, name: string): HttpsError {
  if (e instanceof MemberError) return new HttpsError(e.code, e.message);
  logger.error(`${name} failed`, { step: name, name: (e as Error)?.name });
  return new HttpsError("internal", `${name} failed`);
}

// 앱의 "지금 확인". 유저당·전체 60초 제한이 있고, 동기화가 실패해도 현재 값을 돌려준다.
export const refreshNow = onCall(
  { region: "asia-northeast3", secrets: [streamerClientSecret, tokenEncKey] },
  async (request) => {
    const db = getFirestore();
    try {
      return await runRefreshNow(
        {
          readMember: async (uid) => {
            const snap = await db.doc(`members/${uid}`).get();
            if (!snap.exists) return null;
            const d = snap.data()!;
            return {
              member: memberSnapshot(uid, d),
              lastRefreshAtMs: (d.lastRefreshAt as Timestamp | undefined)?.toMillis() ?? null,
            };
          },
          touchRefresh: async (uid, atMs) => {
            await db.doc(`members/${uid}`).update({ lastRefreshAt: Timestamp.fromMillis(atMs) });
          },
          reserveSync: (nowMs) =>
            db.runTransaction(async (tx) => {
              const ref = db.doc("syncStatus/streamer");
              const last = ((await tx.get(ref)).get("lastRefreshAttemptAt") as Timestamp | undefined)?.toMillis();
              if (last !== undefined && nowMs - last < 60_000) return false;
              tx.set(ref, { lastRefreshAttemptAt: Timestamp.fromMillis(nowMs) }, { merge: true });
              return true;
            }),
          readStatus: readSyncStatus,
          runSync: async () => {
            await runSubscriberSync(subscriberSyncDeps());
          },
          now: () => Date.now(),
          log: logger,
        },
        request.auth?.uid,
      );
    } catch (e) {
      throw toHttpsError(e, "refreshNow");
    }
  },
);

// 관리자가 회원에게 구독 개월수를 직접 부여하거나(months>0) 회수한다(months=0).
export const grantSubMonth = onCall({ region: "asia-northeast3" }, async (request) => {
  const db = getFirestore();
  try {
    await runGrantSubMonth(
      {
        isAdmin: async (uid) => (await db.doc(`admins/${uid}`).get()).exists,
        readMember: async (uid) => {
          const snap = await db.doc(`members/${uid}`).get();
          return snap.exists ? memberSnapshot(uid, snap.data()!) : null;
        },
        writeGrant: async (uid, g) => {
          await db.doc(`members/${uid}`).update({
            grantedSubMonth: g.grantedSubMonth,
            grantedUntil: g.grantedUntilMs === null ? null : Timestamp.fromMillis(g.grantedUntilMs),
            grantNote: g.grantNote,
            claim: g.claim,
          });
        },
        setClaims: (uid, claims) => getAuth().setCustomUserClaims(uid, claims),
        now: () => Date.now(),
        log: logger,
      },
      request.auth?.uid,
      request.data,
    );
    return { ok: true };
  } catch (e) {
    throw toHttpsError(e, "grantSubMonth");
  }
});

// 내 기록 지우기. members 문서와 Auth 사용자를 지운다.
export const deleteMyData = onCall({ region: "asia-northeast3" }, async (request) => {
  const db = getFirestore();
  try {
    return await runDeleteMyData(
      {
        deleteMember: async (uid) => {
          await db.doc(`members/${uid}`).delete();
        },
        deleteUser: (uid) => getAuth().deleteUser(uid),
      },
      request.auth?.uid,
    );
  } catch (e) {
    throw toHttpsError(e, "deleteMyData");
  }
});
