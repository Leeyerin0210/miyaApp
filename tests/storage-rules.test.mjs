/**
 * storage.rules 검증.
 *
 * Firestore가 숨김 테마를 가려도 파일이 열려 있으면 은폐가 아니다. 이 파일은
 * 그 두 층이 같은 판정을 하는지를 고정한다.
 *
 * 특히 확인할 것: 목소리·영상 경로에는 themeId가 없어서 규칙이 `voices/{id}`
 * 문서를 짚어야 한다. 거기서 얻은 themeId로 테마 문서까지 보면 조회가 세 번이
 * 되는데, 실물 Storage는 **두 번까지만** 허용하고 세 번째는 거부한다.
 * 그래서 개방 방식(unlockMethod)을 에셋 문서에 복사해 두고 테마 문서는 짚지 않는다.
 *
 * <경고> 에뮬레이터는 이 조회 한도를 재현하지 않는다. 규칙을 고칠 때 조회 수가
 * 늘지 않았는지는 사람이 세어야 하며, 여기가 통과해도 실물에서 막힐 수 있다.
 * 배포 후에는 scripts/probe-storage-read.mjs로 실물을 확인할 것. </경고>
 *
 * 실행: npm test (firestore + storage 에뮬레이터를 함께 띄운다)
 */
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { after, before, describe, it } from "node:test";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import { doc, setDoc } from "firebase/firestore";
import { getBytes, ref, uploadBytes } from "firebase/storage";

const FREE_THEME = "free_theme";
const HIDDEN_THEME = "hidden_theme";

/** 아무것도 개방하지 않은 유저 */
const ALICE = "alice";
/** 숨김 테마를 개방한 유저 */
const BOB = "bob";
/** 관리자 */
const ADMIN = "admin_uid";

const FREE_VOICE = "voices/v_free/audio.mp3";
const HIDDEN_VOICE = "voices/v_hidden/audio.mp3";
const HIDDEN_VIDEO = "videos/vid_hidden/source.mp4";
/** unlockMethod를 아직 복사받지 못한 옛 문서. 백필 전 상태를 재현한다. */
const LEGACY_VOICE = "voices/v_legacy/audio.mp3";
const FREE_THEME_IMAGE = `themes/${FREE_THEME}/main.png`;
const HIDDEN_THEME_IMAGE = `themes/${HIDDEN_THEME}/main.png`;
const DDAY_IMAGE = "ddays/dday1/main.png";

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
    await setDoc(doc(db, "themes", FREE_THEME), { unlockMethod: "free", kind: "skin" });
    await setDoc(doc(db, "themes", HIDDEN_THEME), { unlockMethod: "code", kind: "voicePack" });
    // 에셋 문서는 소속 테마의 unlockMethod를 복사해 들고 있다. Storage 규칙이
    // 테마 문서를 짚지 않고 판정할 수 있어야 조회 한도(2회) 안에 든다.
    await setDoc(doc(db, "voices", "v_free"), { themeId: FREE_THEME, unlockMethod: "free" });
    await setDoc(doc(db, "voices", "v_hidden"), { themeId: HIDDEN_THEME, unlockMethod: "code" });
    await setDoc(doc(db, "videos", "vid_hidden"), { themeId: HIDDEN_THEME, unlockMethod: "code" });
    // 백필 전 문서. 필드가 없다.
    await setDoc(doc(db, "voices", "v_legacy"), { themeId: FREE_THEME });
    await setDoc(doc(db, "users", BOB, "unlocks", HIDDEN_THEME), { via: "code" });
    await setDoc(doc(db, "admins", ADMIN), { grantedAt: 0 });

    // 규칙을 끈 채로 파일을 심는다. 이후 테스트는 읽기 판정만 본다.
    const storage = ctx.storage();
    for (const path of [
      FREE_VOICE,
      HIDDEN_VOICE,
      HIDDEN_VIDEO,
      LEGACY_VOICE,
      FREE_THEME_IMAGE,
      HIDDEN_THEME_IMAGE,
      DDAY_IMAGE,
    ]) {
      await uploadBytes(ref(storage, path), BYTES);
    }
  });
});

after(async () => {
  await testEnv?.cleanup();
});

const anon = () => testEnv.unauthenticatedContext().storage();
const alice = () => testEnv.authenticatedContext(ALICE).storage();
const bob = () => testEnv.authenticatedContext(BOB).storage();
const admin = () => testEnv.authenticatedContext(ADMIN).storage();

describe("목소리 파일 접근", () => {
  it("1. 비인증은 무료 테마 목소리도 받을 수 없다", async () => {
    await assertFails(getBytes(ref(anon(), FREE_VOICE)));
  });

  it("2. 로그인 유저는 무료 테마 목소리를 받을 수 있다", async () => {
    const bytes = await assertSucceeds(getBytes(ref(alice(), FREE_VOICE)));
    assert.equal(bytes.byteLength, BYTES.length);
  });

  it("3. 미개방 유저는 숨김 테마 목소리를 받을 수 없다", async () => {
    await assertFails(getBytes(ref(alice(), HIDDEN_VOICE)));
  });

  it("4. 개방한 유저는 숨김 테마 목소리를 받을 수 있다", async () => {
    const bytes = await assertSucceeds(getBytes(ref(bob(), HIDDEN_VOICE)));
    assert.equal(bytes.byteLength, BYTES.length);
  });

  it("5. 관리자는 숨김 테마 목소리를 받을 수 있다", async () => {
    // 실물에서는 이 경로가 조회 3회(에셋 문서 → 개방 기록 → 관리자 확인)라
    // 한도에 걸린다. 에뮬레이터에서만 통과하는 케이스다 — 관리자도 열어야 하면
    // 관리자 판정을 커스텀 클레임으로 옮겨 조회 없이 끝내야 한다.
    await assertSucceeds(getBytes(ref(admin(), HIDDEN_VOICE)));
  });

  // unlockMethod가 없는 문서(v_legacy)는 여기서 고정하지 않는다. 에뮬레이터는
  // `== 'free'`, `!= 'code'`, `get(키, 기본값)` 어느 쪽으로 써도 열어 주기 때문에
  // 어떻게 적어도 통과하는 시험이 된다. 실물이 어느 쪽으로 실패하는지에 기대는
  // 대신, 백필을 먼저 끝내 필드 없는 문서를 남기지 않는 것으로 막는다.
  // (scripts/backfill-asset-unlock-method.mjs → 그다음 규칙 배포)
});

describe("영상 파일 접근", () => {
  it("6. 미개방 유저는 숨김 테마 영상을 받을 수 없다", async () => {
    await assertFails(getBytes(ref(alice(), HIDDEN_VIDEO)));
  });

  it("7. 개방한 유저는 숨김 테마 영상을 받을 수 있다", async () => {
    await assertSucceeds(getBytes(ref(bob(), HIDDEN_VIDEO)));
  });
});

describe("테마 이미지 접근", () => {
  it("8. 로그인 유저는 무료 테마 이미지를 받을 수 있다", async () => {
    await assertSucceeds(getBytes(ref(alice(), FREE_THEME_IMAGE)));
  });

  it("9. 미개방 유저는 숨김 테마 이미지를 받을 수 없다", async () => {
    // 표지가 열려 있으면 그 테마가 존재한다는 사실이 드러난다.
    await assertFails(getBytes(ref(alice(), HIDDEN_THEME_IMAGE)));
  });

  it("10. 개방한 유저는 숨김 테마 이미지를 받을 수 있다", async () => {
    await assertSucceeds(getBytes(ref(bob(), HIDDEN_THEME_IMAGE)));
  });
});

describe("D-Day 이미지 접근", () => {
  it("11. 비인증은 받을 수 없다", async () => {
    await assertFails(getBytes(ref(anon(), DDAY_IMAGE)));
  });

  it("12. 로그인 유저는 받을 수 있다", async () => {
    await assertSucceeds(getBytes(ref(alice(), DDAY_IMAGE)));
  });
});

describe("쓰기 권한", () => {
  it("13. 일반 유저는 목소리를 올릴 수 없다", async () => {
    await assertFails(uploadBytes(ref(bob(), "voices/v_free/audio.mp3"), BYTES));
  });

  it("14. 관리자는 목소리를 올릴 수 있다", async () => {
    await assertSucceeds(uploadBytes(ref(admin(), "voices/v_free/audio.mp3"), BYTES));
  });

  it("15. 비인증은 아무것도 올릴 수 없다", async () => {
    await assertFails(uploadBytes(ref(anon(), FREE_THEME_IMAGE), BYTES));
  });
});

describe("규칙에 없는 경로", () => {
  it("16. 정의되지 않은 경로는 로그인해도 막힌다", async () => {
    await assertFails(getBytes(ref(alice(), "misc/whatever.bin")));
    await assertFails(uploadBytes(ref(alice(), "misc/whatever.bin"), BYTES));
  });
});
