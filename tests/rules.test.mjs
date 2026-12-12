/**
 * firestore.rules 검증.
 *
 * 규칙은 한 줄만 틀려도 조용히 열리거나 조용히 앱을 망가뜨려서, 이 파일이 그
 * 작업의 안전망이다. 지금 규칙이 지키는 것은 두 가지다 — 읽기에는 세션이
 * 필요하고, 쓰기는 관리자만 한다.
 *
 * 한정 테마 은폐(개방 기록·코드·시도 제한)는 2026-12-02에 걷어냈다. 그때
 * 사라진 컬렉션들이 기본값대로 막혀 있는지도 함께 본다 — 규칙에서 지웠을 뿐
 * 데이터는 남아 있을 수 있어서다.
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
  setDoc,
} from "firebase/firestore";

const THEME = "spring_theme";
const DRAFT_THEME = "work_in_progress";
const PACK = "morning_pack";

/** 평범한 유저 */
const ALICE = "alice";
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
    await setDoc(doc(db, "themes", THEME), { name: "봄바람", font: "ghana" });
    await setDoc(doc(db, "themes", DRAFT_THEME), {
      name: "만들고 있는 테마",
      draft: true,
    });
    await setDoc(doc(db, "voicePacks", PACK), { name: "아침 인사", order: 0 });
    await setDoc(doc(db, "voices", "v1"), { packId: PACK, name: "상냥한 아침" });
    await setDoc(doc(db, "videos", "vid1"), { packId: PACK, name: "아침 영상" });
    await setDoc(doc(db, "admins", ADMIN), { grantedAt: 0 });
    await setDoc(doc(db, "members", `chzzk_${ALICE}`), { channelId: ALICE, subMonth: 3 });
    await setDoc(doc(db, "members", "chzzk_bob"), { channelId: "bob", subMonth: 1 });
    await setDoc(doc(db, "loginTickets", "t1"), { channelId: ALICE });
    await setDoc(doc(db, "private", "chzzkStreamer"), { access: "x" });
    await setDoc(doc(db, "streamerLinkStates", "s1"), { adminUid: ADMIN });
    await setDoc(doc(db, "syncStatus", "members"), { ok: true });
    await setDoc(doc(db, "notices", "n1"), {
      title: "업데이트 안내",
      body: "본문",
      pinned: false,
    });
    await setDoc(doc(db, "liveStatus", "miya"), { status: "OPEN", liveTitle: "방송" });
    // 걷어낸 계층의 잔존 데이터. 규칙에서 빠졌으니 아무도 못 읽어야 한다.
    await setDoc(doc(db, "codes", "SECRET123"), { themeId: THEME, active: true });
    await setDoc(doc(db, "rateLimits", ALICE), { failures: [] });
    await setDoc(doc(db, "users", ALICE), { appliedThemeId: THEME });
  });
});

after(async () => {
  await testEnv?.cleanup();
});

const anon = () => testEnv.unauthenticatedContext().firestore();
const alice = () => testEnv.authenticatedContext(ALICE).firestore();
const adminUser = () => testEnv.authenticatedContext(ADMIN).firestore();

describe("themes 읽기", () => {
  it("1. 로그인 유저는 전체 목록을 조회할 수 있다", async () => {
    const snap = await assertSucceeds(getDocs(collection(alice(), "themes")));
    assert.equal(snap.size, 2);
  });

  // 로그인하지 않은 이용자에게 세션을 만들지 않는다(2026-12-12). 잠기지 않은 콘텐츠는
  // 어차피 모두에게 공개하는 것이라 문턱을 두지 않는다. 구독자 전용 잠금은 Storage 규칙이 한다.
  it("2. 비인증도 조회할 수 있다", async () => {
    const snap = await assertSucceeds(getDocs(collection(anon(), "themes")));
    assert.equal(snap.size, 2);
  });

  it("3. 비인증도 문서 하나를 읽을 수 있고, 쓰지는 못한다", async () => {
    await assertSucceeds(getDoc(doc(anon(), "themes", THEME)));
    await assertFails(setDoc(doc(anon(), "themes", "anon_theme"), { name: "위조" }));
  });

  /**
   * draft는 앱이 거르는 표시일 뿐이고 규칙은 가리지 않는다. 그 사실을 테스트로
   * 못박아 둔다 — "서버가 숨겨 준다"고 착각한 채 감춰야 할 것을 draft에 맡기는
   * 일을 막기 위해서다.
   */
  it("4. 작업 중 테마도 서버는 가리지 않는다", async () => {
    await assertSucceeds(getDoc(doc(alice(), "themes", DRAFT_THEME)));
  });
});

describe("쓰기 권한", () => {
  it("5. 일반 유저는 테마를 쓸 수 없다", async () => {
    await assertFails(setDoc(doc(alice(), "themes", "new_theme"), { name: "위조" }));
  });

  it("6. 일반 유저는 테마를 지울 수 없다", async () => {
    await assertFails(deleteDoc(doc(alice(), "themes", THEME)));
  });

  it("7. 관리자는 테마를 쓸 수 있다", async () => {
    await assertSucceeds(setDoc(doc(adminUser(), "themes", "admin_theme"), { name: "관리자" }));
  });
});

describe("voices·videos", () => {
  it("8. 로그인 유저는 목소리 전체를 조회할 수 있다", async () => {
    await assertSucceeds(getDocs(collection(alice(), "voices")));
  });

  it("9. 비인증도 목소리를 읽을 수 있다", async () => {
    await assertSucceeds(getDocs(collection(anon(), "voices")));
  });

  it("10. 영상도 같은 규칙을 따른다", async () => {
    await assertSucceeds(getDocs(collection(alice(), "videos")));
    await assertSucceeds(getDocs(collection(anon(), "videos")));
  });

  it("11. 일반 유저는 목소리를 쓸 수 없다", async () => {
    await assertFails(setDoc(doc(alice(), "voices", "v_fake"), { packId: PACK }));
  });
});

describe("appConfig", () => {
  it("업데이트 안내는 로그인과 상관없이 읽는다", async () => {
    await assertSucceeds(getDoc(doc(alice(), "appConfig", "latestRelease")));
    await assertSucceeds(getDoc(doc(anon(), "appConfig", "latestRelease")));
  });

  it("일반 유저는 업데이트 안내를 쓸 수 없고 관리자는 쓸 수 있다", async () => {
    await assertFails(setDoc(doc(alice(), "appConfig", "latestRelease"), { versionCode: 999 }));
    await assertSucceeds(setDoc(doc(adminUser(), "appConfig", "latestRelease"), { versionCode: 2 }));
  });
});

describe("voicePacks", () => {
  it("로그인 유저는 보이스팩을 읽을 수 있다", async () => {
    await assertSucceeds(getDocs(collection(alice(), "voicePacks")));
  });

  it("비인증도 보이스팩을 읽을 수 있다", async () => {
    await assertSucceeds(getDocs(collection(anon(), "voicePacks")));
  });

  it("일반 유저는 보이스팩을 쓸 수 없고 관리자는 쓸 수 있다", async () => {
    await assertFails(setDoc(doc(alice(), "voicePacks", "fake"), { name: "위조" }));
    await assertSucceeds(setDoc(doc(adminUser(), "voicePacks", "admin_pack"), { name: "관리자" }));
  });
});

describe("걷어낸 계층은 아무도 못 읽는다", () => {
  it("12. 코드 문서는 관리자도 읽을 수 없다", async () => {
    await assertFails(getDoc(doc(alice(), "codes", "SECRET123")));
    await assertFails(getDoc(doc(adminUser(), "codes", "SECRET123")));
  });

  it("13. 시도 카운터는 자기 것조차 못 본다", async () => {
    await assertFails(getDoc(doc(alice(), "rateLimits", ALICE)));
  });

  it("14. users 문서는 본인도 읽거나 쓸 수 없다", async () => {
    await assertFails(getDoc(doc(alice(), "users", ALICE)));
    await assertFails(setDoc(doc(alice(), "users", ALICE), { appliedThemeId: "x" }));
  });

  it("15. 개방 기록을 새로 만들 수도 없다", async () => {
    await assertFails(
      setDoc(doc(alice(), "users", ALICE, "unlocks", THEME), { via: "free" }),
    );
  });
});

describe("공지", () => {
  it("16. 비인증도 공지를 읽을 수 있다", async () => {
    const snap = await assertSucceeds(getDoc(doc(anon(), "notices", "n1")));
    assert.equal(snap.get("title"), "업데이트 안내");
  });

  it("17. 일반 유저는 공지를 쓸 수 없다", async () => {
    await assertFails(setDoc(doc(alice(), "notices", "n2"), { title: "위조" }));
  });

  it("18. 관리자는 공지를 쓸 수 있다", async () => {
    await assertSucceeds(setDoc(doc(adminUser(), "notices", "n3"), { title: "공지" }));
  });
});

describe("admins", () => {
  it("19. 자기 관리자 문서는 읽을 수 있다", async () => {
    await assertSucceeds(getDoc(doc(adminUser(), "admins", ADMIN)));
  });

  it("20. 남의 관리자 문서는 읽을 수 없다", async () => {
    await assertFails(getDoc(doc(alice(), "admins", ADMIN)));
  });

  it("21. 관리자 자격은 아무도 스스로 줄 수 없다", async () => {
    await assertFails(setDoc(doc(alice(), "admins", ALICE), { grantedAt: 0 }));
    await assertFails(setDoc(doc(adminUser(), "admins", ALICE), { grantedAt: 0 }));
  });
});

describe("liveStatus", () => {
  it("22. 로그인 유저는 방송 상태를 읽을 수 있다", async () => {
    const snap = await assertSucceeds(getDoc(doc(alice(), "liveStatus", "miya")));
    assert.equal(snap.get("status"), "OPEN");
  });

  it("23. 비인증도 방송 상태를 읽을 수 있다", async () => {
    await assertSucceeds(getDoc(doc(anon(), "liveStatus", "miya")));
  });

  it("24. 관리자도 방송 상태를 쓸 수 없다", async () => {
    await assertFails(setDoc(doc(adminUser(), "liveStatus", "miya"), { status: "CLOSE" }));
    await assertFails(setDoc(doc(alice(), "liveStatus", "miya"), { status: "CLOSE" }));
  });
});

describe("members·loginTickets·private·syncStatus", () => {
  // members 문서 ID는 uid(`chzzk_{channelId}`)다.
  const aliceUid = `chzzk_${ALICE}`;
  const fan = () => testEnv.authenticatedContext(aliceUid).firestore();

  it("자기 members 문서는 읽는다", async () => {
    const snap = await assertSucceeds(getDoc(doc(fan(), "members", aliceUid)));
    assert.equal(snap.get("subMonth"), 3);
  });

  it("남의 members 문서는 못 읽는다", async () => {
    await assertFails(getDoc(doc(fan(), "members", "chzzk_bob")));
    await assertFails(getDoc(doc(anon(), "members", aliceUid)));
  });

  it("관리자는 members를 읽는다", async () => {
    await assertSucceeds(getDoc(doc(adminUser(), "members", "chzzk_bob")));
  });

  it("members는 본인도 쓸 수 없다", async () => {
    await assertFails(setDoc(doc(fan(), "members", aliceUid), { subMonth: 99 }));
    await assertFails(setDoc(doc(adminUser(), "members", aliceUid), { subMonth: 99 }));
  });

  it("loginTickets·private는 관리자도 못 읽는다", async () => {
    await assertFails(getDoc(doc(adminUser(), "loginTickets", "t1")));
    await assertFails(getDoc(doc(adminUser(), "private", "chzzkStreamer")));
    await assertFails(setDoc(doc(adminUser(), "loginTickets", "t2"), { channelId: "x" }));
    await assertFails(setDoc(doc(adminUser(), "private", "x"), { a: 1 }));
  });

  it("streamerLinkStates는 관리자도 못 읽고 못 쓴다", async () => {
    await assertFails(getDoc(doc(adminUser(), "streamerLinkStates", "s1")));
    await assertFails(setDoc(doc(adminUser(), "streamerLinkStates", "s2"), { adminUid: ADMIN }));
    await assertFails(getDoc(doc(anon(), "streamerLinkStates", "s1")));
  });

  it("syncStatus는 관리자만 읽는다", async () => {
    await assertSucceeds(getDoc(doc(adminUser(), "syncStatus", "members")));
    await assertFails(getDoc(doc(fan(), "syncStatus", "members")));
    await assertFails(setDoc(doc(adminUser(), "syncStatus", "members"), { ok: false }));
  });
});
