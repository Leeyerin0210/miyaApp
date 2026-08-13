/**
 * voices·videos 문서에 소속 테마의 unlockMethod를 복사해 넣는다.
 *
 * Storage 규칙은 Firestore를 두 번까지만 짚을 수 있다. 에셋 파일을 판정하려면
 * 에셋 문서를 한 번 짚어야 하는데, 거기서 얻은 themeId로 테마 문서까지 보면
 * 세 번이 되어 거부로 떨어진다. 그래서 개방 방식을 에셋 문서에 함께 둔다.
 *
 * **이 백필을 끝낸 뒤에 storage.rules를 배포해야 한다.** 필드 없는 문서를 남긴
 * 채 규칙만 올리면 잠긴 에셋이 열릴 수 있다(storage.rules 주석 참고).
 *
 * 실행: node scripts/backfill-asset-unlock-method.mjs [--dry-run]
 */
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const admin = require("firebase-admin");

const dryRun = process.argv.includes("--dry-run");
const serviceAccount = JSON.parse(readFileSync(new URL("./service-account.json", import.meta.url), "utf8"));

admin.initializeApp({ credential: admin.credential.cert(serviceAccount) });
const db = admin.firestore();

// 테마 문서를 한 번만 읽어 둔다. 에셋마다 다시 묻지 않으려는 것이다.
const themes = new Map();
for (const theme of (await db.collection("themes").get()).docs) {
  // 옛 테마 문서에는 unlockMethod가 없다. 앱·어드민과 같게 무료로 본다
  // (app/.../ThemeDocMapping.kt, admin/src/themes/types.ts).
  themes.set(theme.id, theme.get("unlockMethod") === "code" ? "code" : "free");
}
console.log(`테마 ${themes.size}개 확인\n`);

for (const collection of ["voices", "videos"]) {
  const assets = await db.collection(collection).get();
  let written = 0;
  let skipped = 0;
  const orphans = [];

  for (const asset of assets.docs) {
    const themeId = asset.get("themeId");
    const unlockMethod = themes.get(themeId);

    if (!unlockMethod) {
      // 소속 테마가 없는 에셋. 값을 지어내지 않고 남겨 둔다 — 규칙이 막을 것이고,
      // 여기서 'code'로 찍어 두면 테마가 되살아나도 잠긴 채로 남는다.
      orphans.push(`${collection}/${asset.id} (themeId=${themeId ?? "없음"})`);
      continue;
    }

    if (asset.get("unlockMethod") === unlockMethod) {
      skipped++;
      continue;
    }

    console.log(`  ${collection}/${asset.id}: ${asset.get("unlockMethod") ?? "(없음)"} → ${unlockMethod}`);
    if (!dryRun) await asset.ref.set({ unlockMethod }, { merge: true });
    written++;
  }

  console.log(`${collection}: ${written}개 ${dryRun ? "갱신 예정" : "갱신"}, ${skipped}개 이미 일치`);
  if (orphans.length) {
    console.log(`  ⚠ 테마를 찾지 못해 건너뜀 ${orphans.length}개 — 규칙상 읽을 수 없다:`);
    for (const orphan of orphans) console.log(`      ${orphan}`);
  }
}

if (dryRun) console.log("\n--dry-run 이므로 아무것도 쓰지 않았다.");
