// 갤러리 보이스팩 탭을 확인하기 위한 더미 보이스팩 5개.
//
// 실제 녹음이 아직 없으므로, 짧은 테스트 음 파일 하나를 Storage에 올리고 모든
// 더미 목소리가 그 파일을 가리키게 한다. 미리듣기·다운로드까지 실제로 동작하게
// 하려는 것이다. URL은 관리자 웹(buildStorageUrl)과 같은 토큰 없는 형식이라
// 앱이 세션 토큰을 붙여 읽는다.
//
// 문서 id가 전부 `dummy_` 로 시작하므로 실데이터와 섞이지 않고, 한 번에 지울 수 있다.
//
// 만들기: node seed-dummy-voicepacks.mjs --audio <소리 파일.m4a>
//   예) ffmpeg -f lavfi -i "sine=frequency=660:duration=1.5" -c:a aac tone.m4a
// 지우기: node seed-dummy-voicepacks.mjs --delete
//
// 키는 seed-firestore.mjs와 같다 (GOOGLE_APPLICATION_CREDENTIALS 또는 ./service-account.json).
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import { initializeApp, cert } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";

const __dirname = dirname(fileURLToPath(import.meta.url));
const keyPath = process.env.GOOGLE_APPLICATION_CREDENTIALS
  || join(__dirname, "service-account.json");
const serviceAccount = JSON.parse(readFileSync(keyPath, "utf8"));
const BUCKET = `${serviceAccount.project_id}.firebasestorage.app`;
initializeApp({ credential: cert(serviceAccount), storageBucket: BUCKET });
const db = getFirestore();
const AUDIO_PATH = "voices/dummy_shared/audio.m4a";

const PACKS = [
  { name: "아침 기상 보이스팩", voices: ["일어나 아침이야", "늦잠 자면 혼난다", "오늘도 화이팅"] },
  { name: "생일 축하 보이스팩", voices: ["생일 축하해", "선물은 나야"] },
  { name: "응원 보이스팩", voices: ["넌 할 수 있어", "조금만 더 힘내", "내가 옆에 있을게", "잘하고 있어"] },
  { name: "잘자요 보이스팩", voices: ["이제 잘 시간이야", "좋은 꿈 꿔"] },
  { name: "방송 시작 보이스팩", voices: ["방송 시작했어", "빨리 와", "기다리고 있었지?"] },
];

const packId = (i) => `dummy_voicepack_${i + 1}`;
const voiceId = (i, j) => `dummy_voice_${i + 1}_${j + 1}`;

async function create() {
  const audioArg = process.argv.indexOf("--audio");
  if (audioArg < 0 || !process.argv[audioArg + 1]) {
    throw new Error("--audio <소리 파일> 을 넘겨야 한다");
  }
  await getStorage().bucket().upload(process.argv[audioArg + 1], {
    destination: AUDIO_PATH,
    metadata: { contentType: "audio/mp4" },
  });
  const sample =
    `https://firebasestorage.googleapis.com/v0/b/${BUCKET}/o/` +
    `${encodeURIComponent(AUDIO_PATH)}?alt=media&v=${Date.now()}`;

  const batch = db.batch();
  PACKS.forEach((pack, i) => {
    batch.set(db.collection("themes").doc(packId(i)), {
      name: pack.name,
      kind: "voicePack",
      draft: false,
      isDefault: false,
      order: 100 + i,
      fontType: "DEFAULT",
      primaryLight: "#C5A059",
      primaryDark: "#D9B978",
    });
    pack.voices.forEach((name, j) => {
      batch.set(db.collection("voices").doc(voiceId(i, j)), {
        themeId: packId(i),
        name,
        audioUrl: sample,
      });
    });
  });
  await batch.commit();
  const voiceCount = PACKS.reduce((n, p) => n + p.voices.length, 0);
  console.log(`더미 보이스팩 ${PACKS.length}개, 목소리 ${voiceCount}개를 만들었다.`);
}

async function remove() {
  const batch = db.batch();
  const themes = await db.collection("themes").get();
  const voices = await db.collection("voices").get();
  const doomed = [...themes.docs, ...voices.docs].filter((d) => d.id.startsWith("dummy_"));
  doomed.forEach((d) => batch.delete(d.ref));
  await batch.commit();
  await getStorage().bucket().file(AUDIO_PATH).delete({ ignoreNotFound: true });
  console.log(`dummy_ 문서 ${doomed.length}개를 지웠다.`);
}

(process.argv.includes("--delete") ? remove() : create()).catch((e) => {
  console.error(e);
  process.exit(1);
});
