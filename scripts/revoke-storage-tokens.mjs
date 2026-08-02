// Storage 다운로드 토큰 폐기 스크립트
//
// 왜 필요한가
// -----------
// 어드민이 예전에 `getDownloadURL()`로 받은 URL에는 `?token=<uuid>`가 붙어 있다.
// 그 토큰은 **보안 규칙을 통째로 우회한다** — 토큰을 가진 쪽이 곧 권한을 가진
// 쪽이다. 그래서 storage.rules를 아무리 조여도, 이미 발급된 토큰이 살아 있는
// 동안에는 URL 한 줄만 새어 나가면 로그인 없이 누구나 파일을 받을 수 있다.
//
// 이 스크립트는 버킷의 모든 객체에서 그 토큰 메타데이터를 지운다. 실행하는
// 순간부터 기존에 유출된 URL은 전부 죽는다.
//
// 실행 순서가 중요하다
// --------------------
// 1. 앱 새 버전을 먼저 배포한다(Storage SDK 경유 다운로드 + Coil 인증 인터셉터).
//    옛 앱은 토큰 URL에 의존하므로, 토큰을 먼저 지우면 이미지가 깨진다.
// 2. 어드민을 배포한다(더 이상 토큰을 발급하지 않는다).
// 3. storage.rules를 배포한다.
// 4. 마지막에 이 스크립트를 돌린다.
//
// Firestore 문서는 건드리지 않아도 된다. 문서에 남은 옛 URL의 `?token=`은
// 죽은 값이 되지만, 앱은 URL에서 버킷과 경로만 취하고(getReferenceFromUrl)
// Coil 인터셉터는 그 파라미터를 떼어 내므로 그대로 동작한다.
//
// 사용법
// ------
//   node revoke-storage-tokens.mjs --dry-run     # 무엇이 바뀌는지만 본다
//   node revoke-storage-tokens.mjs               # 실제로 폐기한다
//
// 자격 증명은 seed-firestore.mjs와 같다(GOOGLE_APPLICATION_CREDENTIALS 또는
// scripts/service-account.json). 버킷 이름은 STORAGE_BUCKET 환경변수로 넘기거나
// 서비스 계정의 project_id에서 유추한다.
import { existsSync, readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import { initializeApp, cert } from "firebase-admin/app";
import { getStorage } from "firebase-admin/storage";

const __dirname = dirname(fileURLToPath(import.meta.url));
const DRY_RUN = process.argv.includes("--dry-run");
const FORCE = process.argv.includes("--force");

const keyPath = process.env.GOOGLE_APPLICATION_CREDENTIALS
  || join(__dirname, "service-account.json");
const serviceAccount = JSON.parse(readFileSync(keyPath, "utf8"));

const bucketName = process.env.STORAGE_BUCKET
  || `${serviceAccount.project_id}.firebasestorage.app`;

/**
 * 이 키가 정말 미야 프로젝트 것인지 확인한다.
 *
 * 실제로 다른 프로젝트(교회 주보 앱)의 키를 놓고 돌린 적이 있다. 토큰 폐기는
 * 되돌릴 수 없고, 남의 앱 이미지를 통째로 죽였을 것이다. 앱이 쓰는
 * google-services.json이 저장소에 있으니 그것을 기준으로 삼는다.
 */
function assertMiyaProject() {
  const gsPath = join(__dirname, "..", "app", "google-services.json");
  if (!existsSync(gsPath)) {
    console.warn(
      "경고: app/google-services.json이 없어 프로젝트를 대조하지 못했다.\n"
      + `      ${serviceAccount.project_id} 가 맞는지 직접 확인하고 진행할 것.\n`,
    );
    return;
  }

  const expected = JSON.parse(readFileSync(gsPath, "utf8")).project_info?.project_id;
  if (!expected || expected === serviceAccount.project_id) return;

  console.error(
    `프로젝트가 어긋난다. 폐기는 되돌릴 수 없으므로 멈춘다.\n\n`
    + `  서비스 계정 키: ${serviceAccount.project_id}\n`
    + `  앱이 쓰는 프로젝트: ${expected}\n\n`
    + `Firebase 콘솔에서 "${expected}" 프로젝트를 열고 새 비공개 키를 받아\n`
    + `scripts/service-account.json에 놓을 것.\n`
    + `의도한 것이 맞다면 --force로 넘길 수 있다.`,
  );
  process.exit(1);
}

if (!FORCE) assertMiyaProject();

initializeApp({ credential: cert(serviceAccount), storageBucket: bucketName });

const TOKEN_KEY = "firebaseStorageDownloadTokens";

/** 미야가 쓰는 최상위 경로. 이것 말고는 나오지 않아야 정상이다. */
const KNOWN_PREFIXES = ["themes/", "voices/", "videos/", "ddays/"];

async function run() {
  const bucket = getStorage().bucket();
  console.log(`프로젝트: ${serviceAccount.project_id}`);
  console.log(`버킷: ${bucket.name}${DRY_RUN ? "  (dry-run — 아무것도 바꾸지 않는다)" : ""}`);

  const [files] = await bucket.getFiles();
  if (files.length === 0) {
    console.log("객체가 없다. 확인할 것: 버킷 이름이 맞는가?");
    return;
  }

  // 프로젝트 대조를 통과했더라도, 버킷 안이 미야의 것으로 보이지 않으면 멈춘다.
  // STORAGE_BUCKET을 손으로 잘못 넘긴 경우가 여기서 걸린다.
  const strays = files.filter((f) => !KNOWN_PREFIXES.some((p) => f.name.startsWith(p)));
  if (!FORCE && strays.length > 0) {
    console.error(
      `\n미야의 것이 아닌 경로가 ${strays.length}개 보인다. 멈춘다.\n`
      + `예: ${strays.slice(0, 3).map((f) => f.name).join(", ")}\n\n`
      + `미야는 ${KNOWN_PREFIXES.join(", ")} 아래만 쓴다.\n`
      + `버킷이 맞는지 확인할 것. 의도한 것이라면 --force.`,
    );
    process.exit(1);
  }

  let revoked = 0;
  let alreadyClean = 0;
  const failures = [];

  for (const file of files) {
    const token = file.metadata?.metadata?.[TOKEN_KEY];
    if (!token) {
      alreadyClean += 1;
      continue;
    }

    if (DRY_RUN) {
      console.log(`  폐기 예정: ${file.name}`);
      revoked += 1;
      continue;
    }

    try {
      // null을 넣으면 그 키가 지워진다. 빈 문자열은 "빈 토큰"으로 남아 버린다.
      await file.setMetadata({ metadata: { [TOKEN_KEY]: null } });
      revoked += 1;
    } catch (e) {
      // 한 파일이 실패해도 나머지는 계속 처리한다. 남은 토큰이 곧 열린 구멍이라
      // 중간에 멈추는 편이 더 나쁘다.
      failures.push({ name: file.name, message: e?.message ?? String(e) });
    }
  }

  console.log(
    `\n전체 ${files.length}개 — ${DRY_RUN ? "폐기 예정" : "폐기함"} ${revoked}개, `
    + `토큰 없음 ${alreadyClean}개, 실패 ${failures.length}개`,
  );

  if (failures.length > 0) {
    console.error("\n실패한 파일 (토큰이 살아 있다. 다시 돌려야 한다):");
    for (const f of failures) console.error(`  ${f.name} — ${f.message}`);
    process.exitCode = 1;
  }
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
