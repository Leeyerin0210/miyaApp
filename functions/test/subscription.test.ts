import { describe, it, expect } from "vitest";
import {
  computeMemberUpdates,
  effectiveSubMonth,
  followDateUpdates,
  type MemberSnapshot,
} from "../src/subscription.js";

const NOW = Date.parse("2026-12-09T00:00:00Z");
const FUTURE = NOW + 86_400_000;
const PAST = NOW - 86_400_000;

const member = (o: Partial<MemberSnapshot> = {}): MemberSnapshot => ({
  uid: "u1",
  channelId: "c1",
  subscribed: false,
  subMonth: 0,
  tier: null,
  grantedSubMonth: null,
  grantedUntilMs: null,
  followDate: null,
  claim: 0,
  ...o,
});

describe("computeMemberUpdates", () => {
  it("목록에 있는 회원은 개월수와 티어를 받는다", () => {
    const [r] = computeMemberUpdates([member()], [{ channelId: "c1", month: 3, tierNo: 1 }], NOW);
    expect(r).toMatchObject({ uid: "u1", subscribed: true, subMonth: 3, tier: 1, claim: 3 });
  });

  it("목록에 없는 회원은 구독 아님이 된다", () => {
    const m = member({ subscribed: true, subMonth: 5, tier: 2 });
    const [r] = computeMemberUpdates([m], [], NOW);
    expect(r).toMatchObject({ subscribed: false, subMonth: 0, tier: null, claim: 0 });
  });

  it("회원이 아닌 구독자는 무시한다", () => {
    const r = computeMemberUpdates([member()], [
      { channelId: "c1", month: 1, tierNo: 1 },
      { channelId: "other", month: 9, tierNo: 2 },
    ], NOW);
    expect(r).toHaveLength(1);
  });

  it("운영자 권한이 크면 클레임은 권한 값", () => {
    const m = member({ grantedSubMonth: 3, grantedUntilMs: FUTURE });
    const [r] = computeMemberUpdates([m], [{ channelId: "c1", month: 1, tierNo: 1 }], NOW);
    expect(r.claim).toBe(3);
    expect(r.subMonth).toBe(1);
  });

  it("만료된 운영자 권한은 무시한다", () => {
    const m = member({ grantedSubMonth: 3, grantedUntilMs: PAST });
    const [r] = computeMemberUpdates([m], [{ channelId: "c1", month: 1, tierNo: 1 }], NOW);
    expect(r.claim).toBe(1);
  });

  it("클레임이 그대로면 claimChanged=false", () => {
    const m = member({ subscribed: true, subMonth: 3, tier: 1, claim: 3 });
    const [r] = computeMemberUpdates([m], [{ channelId: "c1", month: 3, tierNo: 1 }], NOW);
    expect(r.claimChanged).toBe(false);
  });

  it("저장된 클레임이 null이면 항상 바뀐 것으로 본다", () => {
    const m = member({ subscribed: true, subMonth: 3, tier: 1, claim: null });
    const [r] = computeMemberUpdates([m], [{ channelId: "c1", month: 3, tierNo: 1 }], NOW);
    expect(r.claimChanged).toBe(true);
    expect(r.claim).toBe(3);
  });

  it("부여가 만료되고 subMonth는 그대로면 claim 0으로 claimChanged=true", () => {
    const m = member({ grantedSubMonth: 6, grantedUntilMs: PAST, claim: 6 });
    const [r] = computeMemberUpdates([m], [], NOW);
    expect(r.claim).toBe(0);
    expect(r.claimChanged).toBe(true);
  });

  it("클레임이 바뀌면 claimChanged=true", () => {
    const m = member({ subscribed: true, subMonth: 3, tier: 1, claim: 3 });
    const [r] = computeMemberUpdates([m], [{ channelId: "c1", month: 4, tierNo: 1 }], NOW);
    expect(r.claimChanged).toBe(true);
  });

  it("같은 채널이 중복이면 마지막 항목이 이긴다", () => {
    const [r] = computeMemberUpdates([member()], [
      { channelId: "c1", month: 1, tierNo: 1 },
      { channelId: "c1", month: 7, tierNo: 2 },
    ], NOW);
    expect(r).toMatchObject({ subMonth: 7, tier: 2 });
  });
});

describe("effectiveSubMonth", () => {
  it("권한 값이 없거나 만료 시각이 없으면 구독 개월수", () => {
    expect(effectiveSubMonth({ subMonth: 2, grantedSubMonth: 5, grantedUntilMs: null }, NOW)).toBe(2);
    expect(effectiveSubMonth({ subMonth: 2, grantedSubMonth: null, grantedUntilMs: FUTURE }, NOW)).toBe(2);
  });
});

describe("followDateUpdates", () => {
  it("팔로우 날짜가 바뀐 회원만 돌려준다", () => {
    const members = [
      member({ uid: "a", channelId: "ca", followDate: "2026-01-01" }),
      member({ uid: "b", channelId: "cb", followDate: null }),
    ];
    const r = followDateUpdates(members, [
      { channelId: "ca", createdDate: "2026-01-01" },
      { channelId: "cb", createdDate: "2026-02-02" },
    ]);
    expect(r).toEqual([{ uid: "b", followDate: "2026-02-02" }]);
  });

  it("팔로워 목록에서 빠진 회원은 followDate null", () => {
    const members = [member({ uid: "a", channelId: "ca", followDate: "2026-01-01" })];
    expect(followDateUpdates(members, [])).toEqual([{ uid: "a", followDate: null }]);
  });
});
