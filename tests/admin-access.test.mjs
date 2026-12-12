/**
 * 관리자 웹이 쓰는 쿼리가 규칙에서 통과하는지 검증한다.
 *
 * 관리자 웹은 테마 전체를 orderBy('order')로 훑는다. 이 경로가 막히면 관리자가
 * 테마를 고칠 수 없게 되므로 따로 고정한다.
 *
 * 한정 테마가 있던 시절에는 이 파일이 "옛 문서(unlockMethod 없음)도 관리자에게는
 * 보인다"를 같이 지켰다. 목록 쿼리를 좁혀야만 통과하던 규칙이 사라졌으므로 그
 * 걱정도 사라졌다 — 이제 필드가 비어 있어도 목록에 잡힌다.
 */
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { after, before, describe, it } from "node:test";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import { collection, doc, getDocs, orderBy, query, setDoc } from "firebase/firestore";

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
    await setDoc(doc(db, "themes", "normalized"), { name: "정규화됨", order: 0, kind: "skin" });
    // 필드가 비어 있는 옛 문서
    await setDoc(doc(db, "themes", "legacy"), { name: "옛문서", order: 1 });
    await setDoc(doc(db, "themes", "wip"), { name: "작업 중", order: 2, draft: true });
  });
});

after(async () => {
  await testEnv?.cleanup();
});

const admin = () => testEnv.authenticatedContext(ADMIN).firestore();
const nobody = () => testEnv.authenticatedContext(NOBODY).firestore();
const anon = () => testEnv.unauthenticatedContext().firestore();

describe("관리자 웹 접근", () => {
  it("관리자는 테마 전체를 orderBy로 훑을 수 있다", async () => {
    const snap = await assertSucceeds(
      getDocs(query(collection(admin(), "themes"), orderBy("order"))),
    );
    assert.deepEqual(
      snap.docs.map((d) => d.id),
      ["normalized", "legacy", "wip"],
      "옛 문서와 작업 중 테마까지 모두 보여야 관리자가 고칠 수 있다",
    );
  });

  /**
   * 앱도 같은 모양으로 읽는다. 갤러리는 전체 목록을 받아 draft만 걸러내므로,
   * 이 조회가 막히면 갤러리가 빈다.
   */
  it("로그인 유저도 같은 조회가 통과한다", async () => {
    const snap = await assertSucceeds(getDocs(collection(nobody(), "themes")));
    assert.equal(snap.size, 3);
  });

  it("비인증도 같은 조회가 통과한다", async () => {
    await assertSucceeds(getDocs(collection(anon(), "themes")));
  });

  it("관리자가 아니면 쓰기가 막힌다", async () => {
    await assertFails(setDoc(doc(nobody(), "themes", "normalized"), { name: "위조" }));
  });
});
