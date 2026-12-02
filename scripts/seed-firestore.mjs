// Firestore 시드 스크립트 (1회 실행, idempotent)
// 사용법: scripts/README.md 참고
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import { initializeApp, cert } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";

const __dirname = dirname(fileURLToPath(import.meta.url));

const keyPath = process.env.GOOGLE_APPLICATION_CREDENTIALS
  || join(__dirname, "service-account.json");
const serviceAccount = JSON.parse(readFileSync(keyPath, "utf8"));
const seed = JSON.parse(readFileSync(join(__dirname, "seed-data.json"), "utf8"));

initializeApp({ credential: cert(serviceAccount) });
const db = getFirestore();

async function run() {
  const batch = db.batch();

  for (const theme of seed.themes) {
    const { id, ...data } = theme;
    batch.set(db.collection("themes").doc(id), data, { merge: true });
  }
  for (const pack of seed.voicePacks) {
    const { id, ...data } = pack;
    batch.set(db.collection("voicePacks").doc(id), data, { merge: true });
  }
  for (const voice of seed.voices) {
    const { id, ...data } = voice;
    batch.set(db.collection("voices").doc(id), data, { merge: true });
  }

  await batch.commit();
  console.log(
    `Seeded ${seed.themes.length} themes, ${seed.voicePacks.length} voice packs, ${seed.voices.length} voices.`,
  );
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
