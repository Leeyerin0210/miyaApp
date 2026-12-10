import type { Follower, MemberSnapshot, Subscriber } from "./subscription.js";
import { computeMemberUpdates, effectiveSubMonth, followDateUpdates } from "./subscription.js";

/** HttpsError로 바꿀 수 있게 code를 단 오류. firebase-functions에 의존하지 않으려는 것이다. */
export class MemberError extends Error {
  constructor(
    public code: "unauthenticated" | "permission-denied" | "not-found" | "invalid-argument",
    message: string,
  ) {
    super(message);
  }
}

export const STALE_MS = 24 * 60 * 60_000;
const FOLLOWER_STALE_MS = 48 * 60 * 60_000; // 팔로워는 하루 한 번이라 한 번 걸러도 울리지 않게
export const THROTTLE_MS = 60_000;
export const MEMBER_UID_PREFIX = "chzzk_";
const MAX_GRANT_MONTHS = 120;
const MAX_NOTE_LENGTH = 200;

type Log = {
  info(message: string, fields: Record<string, unknown>): void;
  error(message: string, fields: Record<string, unknown>): void;
  warn(message: string, fields: Record<string, unknown>): void;
};

export type SyncStatus = {
  lastSubscriberSyncAt: number | null;
  lastFollowerSyncAt: number | null;
  lastRefreshAttemptAt?: number | null;
};

/**
 * 구독 동기화로 바뀌는 회원 필드. syncedAt은 "바뀐 회원"에만 찍는다(쓰기 최소화).
 * 실행 시각은 syncStatus/streamer.lastSubscriberSyncAt에 따로 남기고, 앱이 보는 "마지막 확인"은 refreshNow가 그 값을 돌려준다.
 */
export type SubscriberFields = {
  subscribed: boolean;
  subMonth: number;
  tier: number | null;
  claim: number;
  syncedAtMs: number;
};

export type SubscriberSyncDeps = {
  getAccessToken(): Promise<string>;
  listSubscribers(accessToken: string): Promise<Subscriber[]>;
  readMembers(): Promise<MemberSnapshot[]>;
  /** 호출자가 500건 한도에 맞춰 배치로 나눠 쓴다. */
  writeMembers(items: Array<{ uid: string; fields: SubscriberFields }>): Promise<void>;
  /** user-not-found(code "auth/user-not-found")는 던져도 된다. 코어가 건너뛴다. */
  setClaims(uid: string, claims: { subMonth: number }): Promise<void>;
  readStatus(): Promise<SyncStatus>;
  writeStatus(patch: Partial<SyncStatus>): Promise<void>;
  now(): number;
  log: Log;
};

const isUserNotFound = (e: unknown) => (e as { code?: string })?.code === "auth/user-not-found";
const errName = (e: unknown) => (e as Error)?.name;

function warnStale(lastMs: number | null, now: number, log: Log, what: string, limitMs: number) {
  if (lastMs !== null && now - lastMs > limitMs) {
    log.error(`${what} sync stale`, { hours: Math.floor((now - lastMs) / 3_600_000) });
  }
}

/**
 * 구독자 목록을 회원에 맞춘다. 목록을 못 받으면 회원 문서도 클레임도 건드리지 않고 던진다
 * (구독자가 잘못 잠기는 것이 가장 나쁜 실패다).
 * 클레임을 문서보다 먼저 쓴다. 문서의 claim(마지막으로 실은 값)과 새 값을 비교하므로, 중간에 실패하거나 부여가 만료돼도 다음 실행에서 바로잡힌다.
 */
export async function runSubscriberSync(deps: SubscriberSyncDeps): Promise<{ members: number; subscribers: number }> {
  const status = await deps.readStatus();
  warnStale(status.lastSubscriberSyncAt, deps.now(), deps.log, "subscriber", STALE_MS); // 가져오기 전에 알려야 실패가 계속돼도 울린다

  let subs: Subscriber[];
  try {
    subs = await deps.listSubscribers(await deps.getAccessToken());
  } catch (e) {
    deps.log.warn("subscriber list failed; members untouched", { step: "subscribers", name: errName(e) });
    throw e;
  }

  const members = await deps.readMembers();
  // 구독 중인 회원이 있는데 목록이 비었으면 치지직 쪽 이상으로 본다. 모두를 잠그느니 건너뛰고
  // 실행 시각도 남기지 않아 stale 경보가 울리게 한다. 공개 전(구독 회원 0명)은 그대로 진행한다.
  if (subs.length === 0) {
    const subscribedMembers = members.filter((m) => m.subscribed).length;
    if (subscribedMembers > 0) {
      deps.log.error("subscriber list empty but members subscribed; skipping", { step: "subscribers", subscribedMembers });
      throw new Error("subscriber list empty but members subscribed");
    }
  }
  const nowMs = deps.now();
  const byUid = new Map(members.map((m) => [m.uid, m]));
  const toWrite: Array<{ uid: string; fields: SubscriberFields }> = [];

  for (const u of computeMemberUpdates(members, subs, nowMs)) {
    const old = byUid.get(u.uid)!;
    if (u.claimChanged) {
      try {
        await deps.setClaims(u.uid, { subMonth: u.claim });
      } catch (e) {
        if (!isUserNotFound(e)) throw e;
        deps.log.warn("auth user missing; member skipped", { step: "claims", uid: u.uid });
        continue;
      }
    }
    if (u.claimChanged || u.subscribed !== old.subscribed || u.subMonth !== old.subMonth || u.tier !== old.tier) {
      toWrite.push({
        uid: u.uid,
        fields: { subscribed: u.subscribed, subMonth: u.subMonth, tier: u.tier, claim: u.claim, syncedAtMs: nowMs },
      });
    }
  }
  if (toWrite.length > 0) await deps.writeMembers(toWrite);
  await deps.writeStatus({ lastSubscriberSyncAt: nowMs });
  return { members: members.length, subscribers: subs.length };
}

export type FollowerSyncDeps = {
  getAccessToken(): Promise<string>;
  listFollowers(accessToken: string): Promise<Follower[]>;
  readMembers(): Promise<MemberSnapshot[]>;
  writeFollowDates(items: Array<{ uid: string; followDate: string | null }>): Promise<void>;
  readStatus(): Promise<SyncStatus>;
  writeStatus(patch: Partial<SyncStatus>): Promise<void>;
  now(): number;
  log: Log;
};

/** 팔로워 목록으로 followDate만 맞춘다. 목록 실패 시 아무것도 쓰지 않는다. */
export async function runFollowerSync(deps: FollowerSyncDeps): Promise<{ members: number; followers: number }> {
  const status = await deps.readStatus();
  warnStale(status.lastFollowerSyncAt, deps.now(), deps.log, "follower", FOLLOWER_STALE_MS);

  let followers: Follower[];
  try {
    followers = await deps.listFollowers(await deps.getAccessToken());
  } catch (e) {
    deps.log.warn("follower list failed; members untouched", { step: "followers", name: errName(e) });
    throw e;
  }
  const members = await deps.readMembers();
  const updates = followDateUpdates(members, followers);
  if (updates.length > 0) await deps.writeFollowDates(updates);
  await deps.writeStatus({ lastFollowerSyncAt: deps.now() });
  return { members: members.length, followers: followers.length };
}

// ---- refreshNow ----

export type RefreshNowDeps = {
  /** 회원 문서와 마지막 지금 확인 시각. 없으면 null. */
  readMember(uid: string): Promise<{ member: MemberSnapshot; lastRefreshAtMs: number | null } | null>;
  touchRefresh(uid: string, atMs: number): Promise<void>;
  /**
   * 전체 60초 제한 자리를 트랜잭션으로 잡는다. 60초 안에 이미 시도가 있었으면 false.
   * 동기화 성공 여부와 무관하게 시도 시각을 쓰므로 실패가 계속돼도 치지직을 두드리지 않는다.
   */
  reserveSync(nowMs: number): Promise<boolean>;
  readStatus(): Promise<SyncStatus>;
  /** 구독 동기화 한 번. 실패하면 던진다. */
  runSync(): Promise<void>;
  now(): number;
  log: Log;
};

export type RefreshNowResult = { subMonth: number; subscribed: boolean; syncedAt: number | null; stale?: boolean };

export function requireMemberUid(uid: string | undefined): string {
  if (!uid) throw new MemberError("unauthenticated", "login required");
  if (!uid.startsWith(MEMBER_UID_PREFIX)) throw new MemberError("permission-denied", "chzzk login required");
  return uid;
}

/**
 * 지금 확인. 유저당·전체 60초 안이면 동기화 없이 현재 값을 돌려준다.
 * 동기화가 실패해도 앱에는 현재 값과 stale:true를 돌려준다(던지지 않는다).
 */
export async function refreshNow(deps: RefreshNowDeps, authUid: string | undefined): Promise<RefreshNowResult> {
  const uid = requireMemberUid(authUid);
  const first = await deps.readMember(uid);
  if (!first) throw new MemberError("not-found", "member not found");
  const status = await deps.readStatus();
  const now = deps.now();

  const result = (m: MemberSnapshot, s: SyncStatus, stale?: boolean): RefreshNowResult => ({
    subMonth: effectiveSubMonth(m, deps.now()),
    subscribed: m.subscribed,
    syncedAt: s.lastSubscriberSyncAt,
    ...(stale ? { stale: true } : {}),
  });

  const userThrottled = first.lastRefreshAtMs !== null && now - first.lastRefreshAtMs < THROTTLE_MS;
  if (userThrottled || !(await deps.reserveSync(now))) return result(first.member, status);

  await deps.touchRefresh(uid, now);
  try {
    await deps.runSync();
  } catch (e) {
    deps.log.warn("refreshNow sync failed", { step: "refreshNow", name: errName(e) });
    return result(first.member, status, true);
  }
  const after = (await deps.readMember(uid)) ?? first;
  return result(after.member, await deps.readStatus());
}

// ---- grantSubMonth ----

export type GrantDeps = {
  isAdmin(uid: string): Promise<boolean>;
  readMember(uid: string): Promise<MemberSnapshot | null>;
  writeGrant(
    uid: string,
    grant: { grantedSubMonth: number | null; grantedUntilMs: number | null; grantNote: string | null; claim: number },
  ): Promise<void>;
  setClaims(uid: string, claims: { subMonth: number }): Promise<void>;
  now(): number;
  log: Log;
};

/** 운영자 권한 부여/회수. months=0이면 회수. 저장 뒤 클레임을 다시 계산해 싣는다. */
export async function grantSubMonth(deps: GrantDeps, authUid: string | undefined, data: any): Promise<void> {
  if (!authUid) throw new MemberError("unauthenticated", "login required");
  if (!(await deps.isAdmin(authUid))) throw new MemberError("permission-denied", "admin only");

  const uid = data?.uid;
  if (typeof uid !== "string" || !uid.startsWith(MEMBER_UID_PREFIX)) throw new MemberError("invalid-argument", "bad uid");
  const months = data?.months;
  if (!Number.isInteger(months) || months < 0 || months > MAX_GRANT_MONTHS) {
    throw new MemberError("invalid-argument", "bad months");
  }
  const note = data?.note ?? "";
  if (typeof note !== "string" || note.length > MAX_NOTE_LENGTH) throw new MemberError("invalid-argument", "bad note");
  const untilMs = data?.untilMs;
  if (months > 0 && (typeof untilMs !== "number" || !Number.isFinite(untilMs) || untilMs <= deps.now())) {
    throw new MemberError("invalid-argument", "untilMs must be in the future");
  }

  const member = await deps.readMember(uid);
  if (!member) throw new MemberError("not-found", "member not found");

  const grant =
    months === 0
      ? { grantedSubMonth: null, grantedUntilMs: null, grantNote: null }
      : { grantedSubMonth: months as number, grantedUntilMs: untilMs as number, grantNote: note === "" ? null : note };
  const claim = effectiveSubMonth({ subMonth: member.subMonth, ...grant }, deps.now());
  await deps.setClaims(uid, { subMonth: claim }); // 실패하면 문서도 쓰지 않는다
  await deps.writeGrant(uid, { ...grant, claim });
  deps.log.info("grant", { step: "grant", uid, months });
}

// ---- deleteMyData ----

export type DeleteDeps = {
  deleteMember(uid: string): Promise<void>;
  deleteUser(uid: string): Promise<void>;
};

/** 내 기록 지우기. 문서를 먼저 지우고 Auth 사용자를 지운다(이미 없으면 넘어간다). */
export async function deleteMyData(deps: DeleteDeps, authUid: string | undefined): Promise<{ ok: true }> {
  const uid = requireMemberUid(authUid);
  await deps.deleteMember(uid);
  try {
    await deps.deleteUser(uid);
  } catch (e) {
    if (!isUserNotFound(e)) throw e;
  }
  return { ok: true };
}
