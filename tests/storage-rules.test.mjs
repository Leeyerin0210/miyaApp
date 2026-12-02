/**
 * storage.rules 검증.
 *
 * 파일 접근 판정은 "로그인했는가" 하나로 끝난다. 그래도 이 파일이 필요한 이유는,
 * 규칙에 적지 않은 경로가 열린 채로 나가지 않는지와 쓰기가 관리자에게만 열려
 * 있는지를 못박아 두기 위해서다.
 *
 * 한정 테마 은폐가 있던 시절에는 여기가 훨씬 길었다 — 규칙이 소속 테마의 개방
 * 방식을 firestore.get()으로 짚었고, Storage 규칙의 Firestore 조회 한도(두 번)를
 * 에뮬레이터가 재현하지 않아 "통과해도 실물에서 막힐 수 있다"는 경고를 달고
 * 있었다. 조회가 0번이 된 뒤로 그 위험은 없다.
 *
 * 실행: npm test (firestore + storage 에뮬레이터를 함께 띄운다)
 */
import { readFileSync } from "node:fs";
import { after, before, describe, it } from "node:test";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import { doc, setDoc } from "firebase/firestore";
import { getBytes, ref, uploadBytes } from "firebase/storage";

const THEME = "spring_theme";

/** 평범한 유저 */
const ALICE = "alice";
/** 관리자 */
const ADMIN = "admin_uid";

const VOICE = "voices/v1/audio.mp3";
const VIDEO = "videos/vid1/source.mp4";
const THEME_IMAGE = `themes/${THEME}/main.png`;
const DDAY_IMAGE = "ddays/dday1/main.png";
const NOTICE_IMAGE = "notices/n1/main.png";
const RELEASE_APK = "releases/2/miya.apk";
/** 규칙에 적지 않은 경로. 새 기능이 규칙을 잊고 올라간 상태를 재현한다. */
const UNLISTED = "exports/dump.zip";

const BYTES = new Uint8Array([1, 2, 3, 4]);

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: "miya-rules-test",
    firestore: {
      rules: readFileSync(new URL("../firestore.rules", import.meta.url), "utf8"),
      host: "127.0.0.1",
      port: 8080,
    },
    storage: {
      rules: readFileSync(new URL("../storage.rules", import.meta.url), "utf8"),
      host: "127.0.0.1",
      port: 9199,
    },
  });

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, "themes", THEME), { font: "ghana" });
    await setDoc(doc(db, "voices", "v1"), { packId: "pack1" });
    await setDoc(doc(db, "videos", "vid1"), { packId: "pack1" });
    await setDoc(doc(db, "admins", ADMIN), { grantedAt: 0 });

    // 규칙을 끈 채로 파일을 심는다. 이후 테스트는 읽기 판정만 본다.
    const storage = ctx.storage();
    for (const path of [VOICE, VIDEO, THEME_IMAGE, DDAY_IMAGE, NOTICE_IMAGE, RELEASE_APK, UNLISTED]) {
      await uploadBytes(ref(storage, path), BYTES);
    }
  });
});

after(async () => {
  await testEnv?.cleanup();
});

const anon = () => testEnv.unauthenticatedContext().storage();
const alice = () => testEnv.authenticatedContext(ALICE).storage();
const admin = () => testEnv.authenticatedContext(ADMIN).storage();

describe("파일 읽기", () => {
  it("1. 로그인 유저는 목소리를 받을 수 있다", async () => {
    await assertSucceeds(getBytes(ref(alice(), VOICE)));
  });

  it("2. 비인증은 목소리를 받을 수 없다", async () => {
    await assertFails(getBytes(ref(anon(), VOICE)));
  });

  it("3. 영상도 같다", async () => {
    await assertSucceeds(getBytes(ref(alice(), VIDEO)));
    await assertFails(getBytes(ref(anon(), VIDEO)));
  });

  it("4. 테마 이미지도 같다", async () => {
    await assertSucceeds(getBytes(ref(alice(), THEME_IMAGE)));
    await assertFails(getBytes(ref(anon(), THEME_IMAGE)));
  });

  it("5. D-Day 이미지도 같다", async () => {
    await assertSucceeds(getBytes(ref(alice(), DDAY_IMAGE)));
    await assertFails(getBytes(ref(anon(), DDAY_IMAGE)));
  });

  it("6. 공지 이미지도 같다", async () => {
    await assertSucceeds(getBytes(ref(alice(), NOTICE_IMAGE)));
    await assertFails(getBytes(ref(anon(), NOTICE_IMAGE)));
  });
});

describe("쓰기 권한", () => {
  it("7. 일반 유저는 목소리를 올릴 수 없다", async () => {
    await assertFails(uploadBytes(ref(alice(), "voices/v1/audio.mp3"), BYTES));
  });

  it("8. 관리자는 목소리를 올릴 수 있다", async () => {
    await assertSucceeds(uploadBytes(ref(admin(), "voices/v1/audio.mp3"), BYTES));
  });

  it("9. 비인증은 아무것도 올릴 수 없다", async () => {
    await assertFails(uploadBytes(ref(anon(), "voices/v1/audio.mp3"), BYTES));
  });

  it("10. 일반 유저는 테마 이미지를 올릴 수 없다", async () => {
    await assertFails(uploadBytes(ref(alice(), THEME_IMAGE), BYTES));
  });
});

describe("앱 업데이트 APK", () => {
  it("로그인 유저는 받을 수 있고 비인증은 못 받는다", async () => {
    await assertSucceeds(getBytes(ref(alice(), RELEASE_APK)));
    await assertFails(getBytes(ref(anon(), RELEASE_APK)));
  });

  it("관리자만 올릴 수 있다", async () => {
    await assertFails(uploadBytes(ref(alice(), "releases/3/miya.apk"), BYTES));
    await assertSucceeds(uploadBytes(ref(admin(), "releases/3/miya.apk"), BYTES));
  });
});

describe("규칙에 없는 경로", () => {
  it("11. 로그인해도 읽을 수 없다", async () => {
    await assertFails(getBytes(ref(alice(), UNLISTED)));
  });

  it("12. 관리자도 읽을 수 없다", async () => {
    await assertFails(getBytes(ref(admin(), UNLISTED)));
  });

  it("13. 관리자도 올릴 수 없다", async () => {
    await assertFails(uploadBytes(ref(admin(), UNLISTED), BYTES));
  });
});
