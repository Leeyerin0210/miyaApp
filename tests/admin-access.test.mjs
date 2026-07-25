/**
 * 관리자 웹이 쓰는 쿼리가 새 규칙에서 통과하는지 검증한다.
 *
 * 앱 쪽은 좁힌 쿼리만 쓰지만, 관리자 웹은 테마 전체를 orderBy('order')로 훑는다.
 * 이 경로가 막히면 관리자가 테마를 고칠 수 없게 되므로 따로 고정한다.
 *
 * 특히 unlockMethod 필드가 아직 없는 옛 문서가 섞여 있을 때도 통과해야 한다.
 */
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { after, before, describe, it } from "node:test";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import { collection, doc, getDoc, getDocs, orderBy, query, setDoc } from "firebase/firestore";

const ADMIN = "admin_uid";
const NOBODY = "nobody_uid";

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: "miya-admin-rules-test",
    firestore: {
      rules: readFileSync(new URL("../firestore.rules", import.meta.url), "utf8"),
      host: "127.0.0.1",
      port: 8080,
    },
  });

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, "admins", ADMIN), { grantedAt: new Date() });
    // 정규화된 문서
    await setDoc(doc(db, "themes", "normalized"), {
      name: "정규화됨",
      order: 0,
      unlockMethod: "free",
      kind: "skin",
    });
    // 정규화 전 옛 문서 — unlockMethod·kind가 없다
    await setDoc(doc(db, "themes", "legacy"), { name: "옛문서", order: 1 });
    // 숨김 테마
    await setDoc(doc(db, "themes", "hidden"), {
      name: "숨김",
      order: 2,
      unlockMethod: "code",
      kind: "skin",
    });
    await setDoc(doc(db, "codes", "SECRET123"), { themeId: "hidden", active: true });
  });
});

after(async () => {
  await testEnv?.cleanup();
});

const admin = () => testEnv.authenticatedContext(ADMIN).firestore();
const nobody = () => testEnv.authenticatedContext(NOBODY).firestore();

describe("관리자 웹 접근", () => {
  it("관리자는 테마 전체를 orderBy로 훑을 수 있다", async () => {
    const snap = await assertSucceeds(
      getDocs(query(collection(admin(), "themes"), orderBy("order"))),
    );
    assert.deepEqual(
      snap.docs.map((d) => d.id),
      ["normalized", "legacy", "hidden"],
      "정규화 전 문서와 숨김 테마까지 모두 보여야 관리자가 고칠 수 있다",
    );
  });

  it("관리자는 코드 목록을 볼 수 있다", async () => {
    const snap = await assertSucceeds(getDocs(collection(admin(), "codes")));
    assert.equal(snap.size, 1);
  });

  it("관리자는 정규화 전 문서도 문서 단위로 읽을 수 있다", async () => {
    await assertSucceeds(getDoc(doc(admin(), "themes", "legacy")));
  });

  it("관리자가 아니면 같은 조회가 막힌다", async () => {
    await assertFails(getDocs(query(collection(nobody(), "themes"), orderBy("order"))));
    await assertFails(getDocs(collection(nobody(), "codes")));
  });

  it("정규화 전 문서는 일반 유저에게 문서 단위로도 안 읽힌다", async () => {
    // unlockMethod가 없으면 규칙 판정이 실패해 거부된다. 그래서 정규화가 필요하다.
    await assertFails(getDoc(doc(nobody(), "themes", "legacy")));
  });

  it("정규화 전 문서는 좁힌 목록 쿼리에도 안 잡힌다", async () => {
    // 규칙 문제가 아니라 쿼리 문제다. 필드가 없는 문서는 등호 조건에 매칭되지 않는다.
    const { where } = await import("firebase/firestore");
    const snap = await assertSucceeds(
      getDocs(query(collection(nobody(), "themes"), where("unlockMethod", "==", "free"))),
    );
    assert.deepEqual(snap.docs.map((d) => d.id), ["normalized"]);
  });
});
