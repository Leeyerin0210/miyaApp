/**
 * 배포된 Storage/Firestore 규칙과 저장소의 규칙 파일이 같은지 확인한다. 읽기 전용.
 *
 * 로컬 테스트는 통과하는데 실물에서 막힐 때, 원인이 "규칙이 틀렸다"가 아니라
 * "다른 규칙이 올라가 있다"인지부터 가른다.
 *
 * 실행: node scripts/inspect-deployed-rules.mjs
 */
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { GoogleAuth } = require("google-auth-library");

const serviceAccount = JSON.parse(readFileSync(new URL("./service-account.json", import.meta.url), "utf8"));
const projectId = serviceAccount.project_id;

const auth = new GoogleAuth({
  credentials: serviceAccount,
  scopes: ["https://www.googleapis.com/auth/firebase.readonly"],
});
const client = await auth.getClient();

async function api(url) {
  const res = await client.request({ url });
  return res.data;
}

const { releases = [] } = await api(
  `https://firebaserules.googleapis.com/v1/projects/${projectId}/releases`,
);

console.log("=== 배포된 릴리스 ===");
for (const release of releases) {
  console.log(`  ${release.name.split("/").pop()}`);
  console.log(`    ruleset: ${release.rulesetName.split("/").pop()}`);
  console.log(`    updated: ${release.updateTime}`);
}

for (const release of releases) {
  const shortName = release.name.split("/").pop();
  const ruleset = await api(`https://firebaserules.googleapis.com/v1/${release.rulesetName}`);
  const deployed = ruleset.source.files.map((f) => f.content).join("\n");

  // 릴리스 이름은 Firestore가 `cloud.firestore`, Storage는 버킷 이름 그대로다.
  const localPath = shortName === "cloud.firestore"
    ? new URL("../firestore.rules", import.meta.url)
    : new URL("../storage.rules", import.meta.url);
  const local = readFileSync(localPath, "utf8");

  const same = deployed.trim() === local.trim();
  console.log(`\n=== ${shortName} vs ${localPath.pathname.split("/").pop()} ===`);
  console.log(`  일치: ${same ? "예" : "아니오"}  (배포 ${deployed.length}자 / 로컬 ${local.length}자)`);
  if (!same) {
    // 줄 단위로 어긋난 곳만 뽑는다. 전문을 쏟으면 무엇이 다른지 되레 안 보인다.
    const deployedLines = deployed.trim().split(/\r?\n/);
    const localLines = local.trim().split(/\r?\n/);
    for (let i = 0; i < Math.max(deployedLines.length, localLines.length); i++) {
      if (deployedLines[i] !== localLines[i]) {
        console.log(`  ${i + 1}행`);
        console.log(`    배포: ${deployedLines[i] ?? "(없음)"}`);
        console.log(`    로컬: ${localLines[i] ?? "(없음)"}`);
      }
    }
  }
}
