import assert from "node:assert/strict";
import { test } from "node:test";
import {
  MAX_FAILURES_PER_HOUR,
  MAX_FAILURES_PER_MINUTE,
  isRateLimited,
  normalizeCode,
  pruneFailures,
  themeIdForCode,
} from "./redeem";

const NOW = 1_700_000_000_000;
const MINUTE = 60_000;
const HOUR = 60 * MINUTE;

test("코드를 대문자로 다듬는다", () => {
  assert.equal(normalizeCode("  abc123  "), "ABC123");
  assert.equal(normalizeCode("XYZ789"), "XYZ789");
});

test("형식이 어긋난 코드는 거른다", () => {
  assert.equal(normalizeCode("abc"), null, "4자 미만");
  assert.equal(normalizeCode("A".repeat(33)), null, "32자 초과");
  assert.equal(normalizeCode("ABC-123"), null, "영숫자 아닌 문자");
  assert.equal(normalizeCode(""), null);
  assert.equal(normalizeCode(undefined), null);
  assert.equal(normalizeCode(42), null);
});

test("한 시간이 지난 실패 기록은 버린다", () => {
  const failures = [NOW - HOUR - 1, NOW - HOUR + 1, NOW - MINUTE, NOW];
  assert.deepEqual(pruneFailures(failures, NOW), [NOW - HOUR + 1, NOW - MINUTE, NOW]);
});

test("분당 한도를 넘으면 막는다", () => {
  const justUnder = Array.from({ length: MAX_FAILURES_PER_MINUTE - 1 }, () => NOW - 1_000);
  assert.equal(isRateLimited(justUnder, NOW), false);
  assert.equal(isRateLimited([...justUnder, NOW], NOW), true);
});

test("분당 한도 안이어도 시간당 한도를 넘으면 막는다", () => {
  // 1분 밖에 흩어져 있어 분당 한도에는 걸리지 않는 실패들
  const spread = Array.from({ length: MAX_FAILURES_PER_HOUR }, (_, i) => NOW - (i + 2) * MINUTE);
  assert.equal(isRateLimited(spread, NOW), true);
  assert.equal(isRateLimited(spread.slice(1), NOW), false);
});

test("한 시간이 지난 실패는 한도 계산에서 빠진다", () => {
  const old = Array.from({ length: MAX_FAILURES_PER_HOUR }, () => NOW - HOUR - MINUTE);
  assert.equal(isRateLimited(pruneFailures(old, NOW), NOW), false);
});

test("쓸 수 있는 코드 문서에서만 themeId를 준다", () => {
  assert.equal(themeIdForCode({ active: true, themeId: "halloween" }), "halloween");
});

test("못 쓰는 코드 문서는 전부 null이다", () => {
  assert.equal(themeIdForCode(undefined), null, "문서 없음");
  assert.equal(themeIdForCode({ active: false, themeId: "halloween" }), null, "비활성");
  assert.equal(themeIdForCode({ themeId: "halloween" }), null, "active 필드 없음");
  assert.equal(themeIdForCode({ active: true }), null, "themeId 없음");
  assert.equal(themeIdForCode({ active: true, themeId: "   " }), null, "빈 themeId");
  assert.equal(themeIdForCode({ active: "true", themeId: "halloween" }), null, "active가 문자열");
});
