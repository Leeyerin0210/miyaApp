// 테마 문서 정규화 (1회 실행, idempotent)
//
// 왜 필요한가: 보안 규칙이 갤러리 목록 쿼리를 `unlockMethod == "free"` 로 좁힌
// 것만 통과시키므로, 이 필드가 없는 문서는 쿼리에 잡히지 않아 갤러리에서 조용히
// 사라진다. 옛 문서에는 이 필드가 없다.
//
// 함께 하는 일:
//   - unlockMethod 없음 → "free"
//   - kind 없음 → "skin"
//   - 코드 문서 ID를 대문자로 통일 (서버 함수가 대문자로 대조한다)
//
// 사용법: scripts/README.md 참고 (seed-firestore.mjs와 같은 자격증명을 쓴다)
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import { initializeApp, cert } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";

const __dirname = dirname(fileURLToPath(import.meta.url));

const keyPath = process.env.GOOGLE_APPLICATION_CREDENTIALS
  || join(__dirname, "service-account.json");
const serviceAccount = JSON.parse(readFileSync(keyPath, "utf8"));

initializeApp({ credential: cert(serviceAccount) });
const db = getFirestore();

async function normalizeThemes() {
  const snap = await db.collection("themes").get();
  let touched = 0;
  const batch = db.batch();

  for (const doc of snap.docs) {
    const data = doc.data();
    const patch = {};
    if (data.unlockMethod !== "free" && data.unlockMethod !== "code") {
      patch.unlockMethod = "free";
    }
    if (data.kind !== "skin" && data.kind !== "voicePack") {
      patch.kind = "skin";
    }
    if (Object.keys(patch).length > 0) {
      batch.set(doc.ref, patch, { merge: true });
      touched += 1;
      console.log(`themes/${doc.id} ← ${JSON.stringify(patch)}`);
    }
  }

  if (touched > 0) await batch.commit();
  console.log(`테마 ${snap.size}개 확인, ${touched}개 갱신`);
}

async function uppercaseCodes() {
  const snap = await db.collection("codes").get();
  let moved = 0;

  for (const doc of snap.docs) {
    const upper = doc.id.toUpperCase();
    if (upper === doc.id) continue;
    // 문서 ID는 바꿀 수 없으니 새로 만들고 옛것을 지운다.
    await db.collection("codes").doc(upper).set(doc.data(), { merge: true });
    await doc.ref.delete();
    moved += 1;
    console.log(`codes/${doc.id} → codes/${upper}`);
  }

  console.log(`코드 ${snap.size}개 확인, ${moved}개 대문자로 이동`);
}

async function run() {
  await normalizeThemes();
  await uppercaseCodes();
  console.log("정규화 완료");
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
