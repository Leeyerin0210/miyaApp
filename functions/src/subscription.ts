// 치지직 구독 판정 순수 로직. Firebase 호출 없이 계산만 한다.

export type Subscriber = { channelId: string; month: number; tierNo: number | null };
export type Follower = { channelId: string; createdDate: string };
export type MemberSnapshot = {
  uid: string;
  channelId: string;
  subscribed: boolean;
  subMonth: number;
  tier: number | null;
  grantedSubMonth: number | null;
  grantedUntilMs: number | null;
  followDate: string | null;
  /** 마지막으로 Auth 클레임에 실은 값. 아직 모르면 null(항상 바뀐 것으로 본다). */
  claim: number | null;
};

export type MemberUpdate = {
  uid: string;
  subscribed: boolean;
  subMonth: number;
  tier: number | null;
  claim: number;
  claimChanged: boolean;
};

/** 실제 구독 개월수와 (만료 전) 운영자 부여 값 중 큰 쪽. */
export function effectiveSubMonth(
  m: Pick<MemberSnapshot, "subMonth" | "grantedSubMonth" | "grantedUntilMs">,
  nowMs: number,
): number {
  const grantActive =
    m.grantedSubMonth != null && m.grantedUntilMs != null && m.grantedUntilMs > nowMs;
  return grantActive ? Math.max(m.subMonth, m.grantedSubMonth!) : m.subMonth;
}

/** 구독자 목록 기준으로 회원별 새 구독 상태를 계산한다. 목록에 없는 회원은 구독 아님. */
export function computeMemberUpdates(
  members: MemberSnapshot[],
  subs: Subscriber[],
  nowMs: number,
): MemberUpdate[] {
  const byChannel = new Map<string, Subscriber>();
  for (const s of subs) byChannel.set(s.channelId, s); // 중복이면 마지막이 이긴다

  return members.map((m) => {
    const s = byChannel.get(m.channelId);
    const next = {
      subscribed: s != null,
      subMonth: s?.month ?? 0,
      tier: s?.tierNo ?? null,
    };
    const claim = effectiveSubMonth({ ...m, subMonth: next.subMonth }, nowMs);
    const claimChanged = m.claim !== claim; // 저장된 클레임과 비교해야 부여 만료·어긋남도 바로잡힌다
    return { uid: m.uid, ...next, claim, claimChanged };
  });
}

/** 팔로우 날짜가 바뀐 회원만 돌려준다. 팔로워 목록에 없으면 null. */
export function followDateUpdates(
  members: MemberSnapshot[],
  followers: Follower[],
): Array<{ uid: string; followDate: string | null }> {
  const byChannel = new Map(followers.map((f) => [f.channelId, f.createdDate]));
  return members
    .map((m) => ({ uid: m.uid, followDate: byChannel.get(m.channelId) ?? null, old: m.followDate }))
    .filter((u) => u.followDate !== u.old)
    .map(({ uid, followDate }) => ({ uid, followDate }));
}
