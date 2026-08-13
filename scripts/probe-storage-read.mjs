/**
 * 실제 유저 토큰으로 Storage를 읽어 어떤 규칙 갈래에서 막히는지 가른다. 읽기 전용.
 *
 * 두 경로를 나란히 친다.
 *   ddays/…  — 규칙이 `request.auth != null`만 본다 (Firestore 조회 없음)
 *   videos/… — 규칙이 firestore.get()으로 영상·테마 문서를 짚는다
 * 앞은 되고 뒤가 막히면 원인은 규칙 내용이 아니라 교차 서비스 조회다.
 *
 * 실행: node scripts/probe-storage-read.mjs [uid]
 */
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const admin = require("firebase-admin");

const serviceAccount = JSON.parse(readFileSync(new URL("./service-account.json", import.meta.url), "utf8"));
const google = JSON.parse(readFileSync(new URL("../app/google-services.json", import.meta.url), "utf8"));
const apiKey = google.client[0].api_key[0].current_key;
const uid = process.argv[2] ?? "XIMBrEytSjgtwiYkOTcgAKVhUtS2";

admin.initializeApp({ credential: admin.credential.cert(serviceAccount) });
const bucket = admin.storage().bucket(`${serviceAccount.project_id}.firebasestorage.app`);

// 이미 있는 유저의 uid로 토큰을 만든다. 새 계정을 만들지 않으려는 것이다.
const customToken = await admin.auth().createCustomToken(uid);
const signIn = await fetch(
  `https://identitytoolkit.googleapis.com/v1/accounts:signInWithCustomToken?key=${apiKey}`,
  {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ token: customToken, returnSecureToken: true }),
  },
).then((r) => r.json());

if (!signIn.idToken) {
  console.error("토큰 교환 실패:", signIn);
  process.exit(1);
}
console.log(`유저 ${uid} 토큰 확보\n`);

const [files] = await bucket.getFiles();
const pick = (prefix) => files.find((f) => f.name.startsWith(prefix))?.name;

// 없는 파일도 함께 친다. Storage는 규칙을 먼저 보고, 허용이면 404(없음),
// 거부면 403을 준다. 그래서 존재하지 않는 경로로도 규칙 판정만 떼어 볼 수 있다.
const targets = [
  ["대조군: 규칙에 없는 경로 → 거부(403)가 정상", "misc/nope.bin"],
  ["Firestore 조회 없음 (ddays)", "ddays/nope/main.png"],
  ["Firestore 조회 2번 (themes)", pick("themes/")],
  ["Firestore 조회 2번 (videos)", pick("videos/")],
];

for (const [kind, objectPath] of targets) {
  if (!objectPath) continue;
  const url =
    `https://firebasestorage.googleapis.com/v0/b/${bucket.name}/o/` +
    `${encodeURIComponent(objectPath)}?alt=media`;
  const res = await fetch(url, { headers: { Authorization: `Bearer ${signIn.idToken}` } });
  // 규칙 판정만 가른다. 거부는 403 하나뿐이고, 404는 규칙을 통과한 뒤 파일이
  // 없는 것이다. 없는 경로로 판정을 떼어 보는 것이 이 스크립트의 방식이라(위 주석)
  // res.ok로 가르면 그 404가 거부로 뒤집혀 보인다.
  const allowed = res.status !== 403;
  const detail = res.ok ? `${res.headers.get("content-length")}바이트` : (await res.text()).slice(0, 120).replace(/\s+/g, " ");
  console.log(`${allowed ? "통과" : "거부"}  ${objectPath}`);
  console.log(`      (${kind})  HTTP ${res.status} — ${detail}\n`);
}
