/**
 * firestore.rules 검증.
 *
 * 숨김 테마 은폐가 실제로 서버에서 지켜지는지를 고정한다. 규칙은 한 줄만 틀려도
 * 조용히 열리거나 조용히 앱을 망가뜨려서, 이 파일이 그 작업의 안전망이다.
 *
 * 실행: npm test (에뮬레이터를 띄운 뒤 이 파일을 돌린다)
 */
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { after, before, describe, it } from "node:test";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  query,
  setDoc,
  updateDoc,
  where,
} from "firebase/firestore";

const FREE_THEME = "free_theme";
const HIDDEN_THEME = "hidden_theme";
const CODE = "SECRET123";

/** 아무것도 개방하지 않은 유저 */
const ALICE = "alice";
/** 숨김 테마를 개방한 유저 */
const BOB = "bob";
/** admins 컬렉션에 문서가 있는 유저 */
const ADMIN = "admin_uid";

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: "miya-rules-test",
    firestore: {
      rules: readFileSync(new URL("../firestore.rules", import.meta.url), "utf8"),
      host: "127.0.0.1",
      port: 8080,
    },
  });

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, "themes", FREE_THEME), {
      name: "무료 테마",
      unlockMethod: "free",
      kind: "skin",
    });
    await setDoc(doc(db, "themes", HIDDEN_THEME), {
      name: "숨김 테마",
      unlockMethod: "code",
      kind: "voicePack",
    });
    await setDoc(doc(db, "voices", "v_free"), { themeId: FREE_THEME, name: "무료 목소리" });
    await setDoc(doc(db, "voices", "v_hidden"), { themeId: HIDDEN_THEME, name: "숨김 목소리" });
    await setDoc(doc(db, "videos", "vid_hidden"), { themeId: HIDDEN_THEME, name: "숨김 영상" });
    await setDoc(doc(db, "codes", CODE), { themeId: HIDDEN_THEME, active: true });
    await setDoc(doc(db, "rateLimits", ALICE), { failures: [] });
    // BOB만 숨김 테마를 개방한 상태로 둔다.
    await setDoc(doc(db, "users", BOB, "unlocks", HIDDEN_THEME), { via: "code" });
    await setDoc(doc(db, "admins", ADMIN), { grantedAt: 0 });
    await setDoc(doc(db, "notices", "n1"), {
      title: "업데이트 안내",
      body: "본문",
      pinned: false,
    });
  });
});

after(async () => {
  await testEnv?.cleanup();
});

const anon = () => testEnv.unauthenticatedContext().firestore();
const alice = () => testEnv.authenticatedContext(ALICE).firestore();
const bob = () => testEnv.authenticatedContext(BOB).firestore();
const adminUser = () => testEnv.authenticatedContext(ADMIN).firestore();

describe("themes 은폐", () => {
  it("1. 비인증이 전체 목록을 조회하면 거부된다", async () => {
    await assertFails(getDocs(collection(anon(), "themes")));
  });

  it("2. 비인증이 무료로 좁혀 조회하면 허용된다", async () => {
    const snap = await assertSucceeds(
      getDocs(query(collection(anon(), "themes"), where("unlockMethod", "==", "free"))),
    );
    assert.deepEqual(
      snap.docs.map((d) => d.id),
      [FREE_THEME],
      "숨김 테마가 목록에 섞이면 안 된다",
    );
  });

  it("2-b. 로그인 유저도 좁히지 않은 전체 조회는 거부된다", async () => {
    await assertFails(getDocs(collection(bob(), "themes")));
  });

  it("3. 미개방 유저는 숨김 테마 문서를 읽을 수 없다", async () => {
    await assertFails(getDoc(doc(alice(), "themes", HIDDEN_THEME)));
  });

  it("4. 개방한 유저는 숨김 테마 문서를 읽을 수 있다", async () => {
    const snap = await assertSucceeds(getDoc(doc(bob(), "themes", HIDDEN_THEME)));
    assert.equal(snap.data().name, "숨김 테마");
  });

  it("4-b. 무료 테마는 비인증도 문서 단위로 읽을 수 있다", async () => {
    await assertSucceeds(getDoc(doc(anon(), "themes", FREE_THEME)));
  });
});

describe("codes 차단", () => {
  it("5. 일반 유저는 코드 문서를 읽을 수 없다", async () => {
    await assertFails(getDoc(doc(alice(), "codes", CODE)));
  });

  it("5-b. 일반 유저는 코드 목록을 조회할 수 없다", async () => {
    await assertFails(getDocs(collection(alice(), "codes")));
  });

  it("5-c. 비인증도 마찬가지다", async () => {
    await assertFails(getDoc(doc(anon(), "codes", CODE)));
  });
});

describe("unlocks 위조 차단", () => {
  it("6. 무료 테마는 스스로 개방할 수 있다", async () => {
    await assertSucceeds(
      setDoc(doc(alice(), "users", ALICE, "unlocks", FREE_THEME), {
        via: "free",
        unlockedAt: new Date(),
      }),
    );
  });

  it("7. 코드 전용 테마는 스스로 개방할 수 없다", async () => {
    await assertFails(
      setDoc(doc(alice(), "users", ALICE, "unlocks", HIDDEN_THEME), {
        via: "free",
        unlockedAt: new Date(),
      }),
    );
  });

  it("7-b. via를 code로 속여도 막힌다", async () => {
    await assertFails(
      setDoc(doc(alice(), "users", ALICE, "unlocks", HIDDEN_THEME), {
        via: "code",
        unlockedAt: new Date(),
      }),
    );
  });

  it("7-c. 남의 개방 기록은 만들 수 없다", async () => {
    await assertFails(
      setDoc(doc(alice(), "users", BOB, "unlocks", FREE_THEME), {
        via: "free",
        unlockedAt: new Date(),
      }),
    );
  });

  it("8. 개방 기록은 고칠 수도 지울 수도 없다", async () => {
    await assertFails(updateDoc(doc(bob(), "users", BOB, "unlocks", HIDDEN_THEME), { via: "free" }));
    await assertFails(deleteDoc(doc(bob(), "users", BOB, "unlocks", HIDDEN_THEME)));
  });

  it("8-b. 자기 개방 기록은 읽을 수 있다", async () => {
    await assertSucceeds(getDoc(doc(bob(), "users", BOB, "unlocks", HIDDEN_THEME)));
  });
});

describe("voices·videos 은폐", () => {
  it("9. 미개방 숨김 테마의 목소리는 읽을 수 없다", async () => {
    await assertFails(getDoc(doc(alice(), "voices", "v_hidden")));
  });

  it("9-b. 개방한 유저는 그 목소리를 읽을 수 있다", async () => {
    await assertSucceeds(getDoc(doc(bob(), "voices", "v_hidden")));
  });

  it("9-c. 무료 테마의 목소리는 누구나 읽을 수 있다", async () => {
    await assertSucceeds(getDoc(doc(anon(), "voices", "v_free")));
  });

  it("9-d. 목소리 전체 조회는 숨김이 섞여 거부된다", async () => {
    await assertFails(getDocs(collection(alice(), "voices")));
  });

  it("9-e. 개방한 테마로 좁힌 조회는 허용된다", async () => {
    const snap = await assertSucceeds(
      getDocs(query(collection(bob(), "voices"), where("themeId", "==", HIDDEN_THEME))),
    );
    assert.equal(snap.size, 1);
  });

  it("9-f. 영상도 같은 규칙을 따른다", async () => {
    await assertFails(getDoc(doc(alice(), "videos", "vid_hidden")));
    await assertSucceeds(getDoc(doc(bob(), "videos", "vid_hidden")));
  });
});

describe("rateLimits 차단", () => {
  it("10. 일반 유저는 자기 카운터조차 볼 수 없다", async () => {
    await assertFails(getDoc(doc(alice(), "rateLimits", ALICE)));
    await assertFails(setDoc(doc(alice(), "rateLimits", ALICE), { failures: [] }));
  });
});

describe("공지", () => {
  it("11. 비인증도 공지를 읽을 수 있다", async () => {
    // 홈은 로그인 뒤에만 그려지지만, 규칙에서까지 로그인을 요구할 이유는 없다.
    // ddays·schedules와 같은 취급이다.
    await assertSucceeds(getDoc(doc(anon(), "notices", "n1")));
    await assertSucceeds(getDocs(collection(anon(), "notices")));
  });

  it("12. 일반 유저는 공지를 쓸 수 없다", async () => {
    await assertFails(setDoc(doc(alice(), "notices", "n2"), { title: "가짜" }));
    await assertFails(updateDoc(doc(alice(), "notices", "n1"), { title: "고침" }));
    await assertFails(deleteDoc(doc(alice(), "notices", "n1")));
  });

  it("13. 관리자는 공지를 쓸 수 있다", async () => {
    await assertSucceeds(
      setDoc(doc(adminUser(), "notices", "n_admin"), { title: "관리자 공지", body: "" }),
    );
  });
});
