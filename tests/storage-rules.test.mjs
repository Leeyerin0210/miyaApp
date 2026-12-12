/**
 * storage.rules 검증.
 *
 * 잠기지 않은 파일은 누구나 읽고, 구독자 전용 파일만 커스텀 메타데이터
 * minSubMonth와 Auth 클레임 subMonth를 규칙 안에서 비교해 잠근다(Firestore 조회
 * 없음). 여기서는 잠금 판정(허용·거부·잘못된 값·관리자 예외·목록 조회 차단)과,
 * 규칙에 적지 않은 경로가 열린 채로 나가지 않는지, 쓰기가 관리자에게만 열려
 * 있는지를 못박는다.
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
import { getBytes, listAll, ref, uploadBytes } from "firebase/storage";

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
/** 미리보기 표지. 메타데이터를 찍지 않으므로 로그인 세션이면 누구나 읽는다. */
const THEME_COVER = `themes/${THEME}/cover`;
/** 구독 3개월 이상만 받는 파일(커스텀 메타데이터 minSubMonth). */
const LOCKED_VOICE = "voices/v2/locked.mp3";
const LOCKED_VIDEO = "videos/vid2/locked.mp4";
const LOCKED_THEME_IMAGE = `themes/${THEME}/main_locked.png`;
/** 관리자 입력 실수로 숫자가 아닌 값이 박힌 파일. */
const BROKEN_VOICE = "voices/v3/broken.mp3";
/** 0은 잠금 없음과 같다. */
const ZERO_VOICE = "voices/v4/zero.mp3";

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
    for (const path of [VOICE, VIDEO, THEME_IMAGE, THEME_COVER, DDAY_IMAGE, NOTICE_IMAGE, RELEASE_APK, UNLISTED]) {
      await uploadBytes(ref(storage, path), BYTES);
    }
    const locked = (minSubMonth) => ({ customMetadata: { minSubMonth } });
    await uploadBytes(ref(storage, LOCKED_VOICE), BYTES, locked("3"));
    await uploadBytes(ref(storage, LOCKED_VIDEO), BYTES, locked("3"));
    await uploadBytes(ref(storage, LOCKED_THEME_IMAGE), BYTES, locked("3"));
    await uploadBytes(ref(storage, BROKEN_VOICE), BYTES, locked("abc"));
    await uploadBytes(ref(storage, ZERO_VOICE), BYTES, locked("0"));
  });
});

after(async () => {
  await testEnv?.cleanup();
});

const anon = () => testEnv.unauthenticatedContext().storage();
const alice = () => testEnv.authenticatedContext(ALICE).storage();
const admin = () => testEnv.authenticatedContext(ADMIN).storage();
/** 서버 동기화가 subMonth 클레임을 박은 로그인 팬 */
const fan = (subMonth) => testEnv.authenticatedContext(`fan${subMonth}`, { subMonth }).storage();
/** 앱이 처음 만드는 익명 세션. subMonth 클레임이 없다. */
const anonSession = () =>
  testEnv.authenticatedContext("anon_session", { firebase: { sign_in_provider: "anonymous" } }).storage();

describe("파일 읽기", () => {
  it("1. 로그인 유저는 목소리를 받을 수 있다", async () => {
    await assertSucceeds(getBytes(ref(alice(), VOICE)));
  });

  it("2. 비인증도 목소리를 받을 수 있다", async () => {
    await assertSucceeds(getBytes(ref(anon(), VOICE)));
  });

  it("3. 영상도 같다", async () => {
    await assertSucceeds(getBytes(ref(alice(), VIDEO)));
    await assertSucceeds(getBytes(ref(anon(), VIDEO)));
  });

  it("4. 테마 이미지도 같다", async () => {
    await assertSucceeds(getBytes(ref(alice(), THEME_IMAGE)));
    await assertSucceeds(getBytes(ref(anon(), THEME_IMAGE)));
  });

  it("5. D-Day 이미지도 같다", async () => {
    await assertSucceeds(getBytes(ref(alice(), DDAY_IMAGE)));
    await assertSucceeds(getBytes(ref(anon(), DDAY_IMAGE)));
  });

  it("6. 공지 이미지도 같다", async () => {
    await assertSucceeds(getBytes(ref(alice(), NOTICE_IMAGE)));
    await assertSucceeds(getBytes(ref(anon(), NOTICE_IMAGE)));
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
  it("로그인과 상관없이 받는다", async () => {
    await assertSucceeds(getBytes(ref(alice(), RELEASE_APK)));
    await assertSucceeds(getBytes(ref(anon(), RELEASE_APK)));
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

describe("구독 개월수 잠금", () => {
  it("메타데이터 없는 파일은 로그인하지 않아도 읽는다", async () => {
    await assertSucceeds(getBytes(ref(alice(), VOICE)));
    await assertSucceeds(getBytes(ref(anonSession(), VIDEO)));
    await assertSucceeds(getBytes(ref(anon(), VIDEO)));
  });

  it("미리보기 표지는 누구나 읽는다", async () => {
    await assertSucceeds(getBytes(ref(anonSession(), THEME_COVER)));
    await assertSucceeds(getBytes(ref(anon(), THEME_COVER)));
  });

  it("구독 3개월 파일을 subMonth 3은 읽는다", async () => {
    await assertSucceeds(getBytes(ref(fan(3), LOCKED_VOICE)));
    await assertSucceeds(getBytes(ref(fan(5), LOCKED_VOICE)));
  });

  it("subMonth 2는 못 읽는다", async () => {
    await assertFails(getBytes(ref(fan(2), LOCKED_VOICE)));
  });

  // 옛 버전 앱은 여전히 익명 세션을 만든다. 그 세션도 잠긴 파일은 못 읽어야 한다.
  it("클레임 없는 익명 세션은 못 읽는다", async () => {
    await assertFails(getBytes(ref(anonSession(), LOCKED_VOICE)));
    await assertFails(getBytes(ref(alice(), LOCKED_VOICE)));
  });

  it("비인증은 클레임과 상관없이 못 읽는다", async () => {
    await assertFails(getBytes(ref(anon(), LOCKED_VOICE)));
  });

  it("영상과 테마 이미지에도 같은 잠금이 걸린다", async () => {
    await assertSucceeds(getBytes(ref(fan(3), LOCKED_VIDEO)));
    await assertFails(getBytes(ref(fan(2), LOCKED_VIDEO)));
    await assertSucceeds(getBytes(ref(fan(3), LOCKED_THEME_IMAGE)));
    await assertFails(getBytes(ref(fan(2), LOCKED_THEME_IMAGE)));
  });

  it("관리자는 잠긴 파일도 읽는다", async () => {
    await assertSucceeds(getBytes(ref(admin(), LOCKED_VOICE)));
    await assertSucceeds(getBytes(ref(admin(), LOCKED_THEME_IMAGE)));
  });

  it("minSubMonth 0은 잠금이 아니다", async () => {
    await assertSucceeds(getBytes(ref(alice(), ZERO_VOICE)));
  });

  // 아래 테스트는 규칙의 int() 변환 오류를 일부러 일으킨다. 출력에 찍히는
  // "Type conversion error ... [abc]" 경고는 의도된 것이다(오류는 거부로 처리된다).
  it("숫자가 아닌 minSubMonth는 일반 유저도 구독자도 못 읽는다", async () => {
    await assertFails(getBytes(ref(alice(), BROKEN_VOICE)));
    await assertFails(getBytes(ref(fan(12), BROKEN_VOICE)));
  });

  it("숫자가 아닌 minSubMonth도 관리자는 읽는다", async () => {
    await assertSucceeds(getBytes(ref(admin(), BROKEN_VOICE)));
  });

  it("클레임이 실수(3.0)로 디코딩돼도 3개월 파일을 읽는다", async () => {
    await assertSucceeds(getBytes(ref(fan(3.0), LOCKED_VOICE)));
    await assertFails(getBytes(ref(fan(2.5), LOCKED_VOICE)));
  });

  it("문자열 클레임은 숫자로 쳐 주지 않는다", async () => {
    await assertFails(getBytes(ref(fan("3"), LOCKED_VOICE)));
  });

  it("로그인한 일반 유저는 목록을 조회할 수 없다", async () => {
    await assertFails(listAll(ref(alice(), "voices")));
  });
});
