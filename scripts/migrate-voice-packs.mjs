// 테마와 보이스팩을 나눈다 (1회 실행).
//
// 예전에는 themes 컬렉션이 두 역할을 겸했다 — 앱 외형(스킨)과 목소리·영상의 묶음.
// kind=voicePack인 문서는 묶음 역할만 했다. 이제 묶음은 voicePacks 컬렉션이 맡고,
// 목소리·영상은 packId로 팩을 가리킨다.
//
// 하는 일:
//   1. kind=voicePack 테마 → 같은 ID의 voicePacks 문서로 옮기고 테마 문서는 지운다.
//   2. 목소리·영상이 붙은 스킨 테마 → 같은 ID·이름의 voicePacks 문서를 만든다.
//      테마는 그대로 남는다(외형만 맡는다).
//   3. 목소리·영상 문서에 packId를 채우고 옛 themeId를 지운다. ID를 그대로 쓰므로
//      packId = themeId다.
//   4. 남은 테마 문서에서 kind·fontType(앱이 보지 않던 값)을 지우고, font가 없으면
//      지금까지 앱이 쓰던 가나초콜릿(ghana)을 적는다.
//
// Storage 파일은 건드리지 않는다. 지운 보이스팩 테마에 표지가 있었다면 버킷에 남는다.
//
// 미리 보기(기본, 아무것도 쓰지 않음): node migrate-voice-packs.mjs
// 실제로 쓰기:                        node migrate-voice-packs.mjs --apply
//
// 키는 seed-firestore.mjs와 같다 (GOOGLE_APPLICATION_CREDENTIALS 또는 ./service-account.json).
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import { initializeApp, cert } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";

const __dirname = dirname(fileURLToPath(import.meta.url));
const keyPath = process.env.GOOGLE_APPLICATION_CREDENTIALS
  || join(__dirname, "service-account.json");
const serviceAccount = JSON.parse(readFileSync(keyPath, "utf8"));
initializeApp({ credential: cert(serviceAccount) });
const db = getFirestore();
const APPLY = process.argv.includes("--apply");

async function run() {
  // 키가 엉뚱한 프로젝트 것일 수 있다(README 참고). 무엇을 건드리는지 먼저 보인다.
  console.log(`프로젝트: ${serviceAccount.project_id}${APPLY ? "" : " (미리 보기)"}
`);
  const [themes, packs, voices, videos] = await Promise.all(
    ["themes", "voicePacks", "voices", "videos"].map((c) => db.collection(c).get()),
  );
  const existingPacks = new Set(packs.docs.map((d) => d.id));
  const themeById = new Map(themes.docs.map((d) => [d.id, d]));
  const assets = [...voices.docs, ...videos.docs];

  /** themeId → 그 테마를 가리키는 목소리·영상 수 */
  const assetCount = new Map();
  for (const a of assets) {
    const owner = a.get("packId") || a.get("themeId");
    if (owner) assetCount.set(owner, (assetCount.get(owner) ?? 0) + 1);
  }

  const ops = []; // { label, apply(batch) }

  for (const t of themes.docs) {
    const isLegacyPack = t.get("kind") === "voicePack";
    const hasAssets = (assetCount.get(t.id) ?? 0) > 0;

    if ((isLegacyPack || hasAssets) && !existingPacks.has(t.id)) {
      const pack = {
        name: t.get("name") ?? "",
        draft: t.get("draft") === true,
        order: t.get("order") ?? 0,
      };
      ops.push({
        label: `voicePacks/${t.id} 만들기 ← ${isLegacyPack ? "보이스팩 테마" : "스킨 테마의 목소리·영상"} "${pack.name}" (에셋 ${assetCount.get(t.id) ?? 0}개)`,
        apply: (b) => b.set(db.collection("voicePacks").doc(t.id), pack),
      });
    }

    if (isLegacyPack) {
      ops.push({
        label: `themes/${t.id} 지우기 (보이스팩이었음)`,
        apply: (b) => b.delete(t.ref),
      });
      continue;
    }

    const cleanup = {};
    if (t.get("kind") !== undefined) cleanup.kind = FieldValue.delete();
    if (t.get("fontType") !== undefined) cleanup.fontType = FieldValue.delete();
    if (t.get("font") === undefined) cleanup.font = "ghana";
    if (Object.keys(cleanup).length > 0) {
      ops.push({
        label: `themes/${t.id} 정리: ${Object.keys(cleanup).join(", ")}`,
        apply: (b) => b.update(t.ref, cleanup),
      });
    }
  }

  for (const a of assets) {
    const themeId = a.get("themeId");
    if (a.get("packId") || !themeId) continue;
    const collection = a.ref.parent.id;
    const orphan = !themeById.has(themeId) && !existingPacks.has(themeId);
    ops.push({
      label: `${collection}/${a.id} packId=${themeId}${orphan ? "  ⚠ 가리키던 테마가 없음 — 앱에 안 보인다" : ""}`,
      apply: (b) => b.update(a.ref, { packId: themeId, themeId: FieldValue.delete() }),
    });
  }

  ops.forEach((op) => console.log((APPLY ? "· " : "(미리 보기) ") + op.label));
  if (ops.length === 0) {
    console.log("바꿀 것이 없다. 이미 이관됐다.");
    return;
  }
  if (!APPLY) {
    console.log(`\n${ops.length}건. 실제로 쓰려면 --apply 를 붙여 다시 실행한다.`);
    return;
  }

  // 배치 하나에 500건까지 들어간다.
  for (let i = 0; i < ops.length; i += 400) {
    const batch = db.batch();
    ops.slice(i, i + 400).forEach((op) => op.apply(batch));
    await batch.commit();
  }
  console.log(`\n${ops.length}건을 썼다.`);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
