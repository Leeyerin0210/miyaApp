// 방송 시작 푸시 테스트 전송 스크립트
//
// 운영 서버(functions/src/index.ts)가 보내는 것과 같은 data-only 메시지를
// `miya_live` 토픽으로 보낸다. **실제 프로젝트에 보내면 토픽을 구독한 모든
// 기기에 알림이 간다.** 먼저 --dry-run으로 메시지만 확인할 것. 실제 전송은
// --yes가 있어야 한다. 없으면 보낼 프로젝트·토픽·메시지를 보여 주고 멈춘다.
//
// 사용법
// ------
//   node send-test-live.mjs --dry-run                       # 메시지만 출력, 전송 안 함
//   node send-test-live.mjs --scheduled true --title "게임 방송"         # 보낼 내용만 보여 주고 멈춤
//   node send-test-live.mjs --scheduled true --title "게임 방송" --yes   # 실제 전송
//   node send-test-live.mjs --ago-min 12 --yes              # openedAt을 12분 전으로(10분 신선도 규칙 확인)
//   node send-test-live.mjs --key my-fixed-key --yes        # liveKey 고정(중복 억제 확인)
//
// 인자: --scheduled true|false (기본 false) · --title "..." · --ago-min N (기본 0)
//       --key <liveKey> (기본 test-<현재 ms>) · --dry-run · --yes(실제 전송 확인)
//
// 값을 받는 인자 뒤에 값이 없거나 값이 --로 시작하면 거절한다(--title --dry-run 처럼
// 쓰면 --dry-run이 제목으로 먹혀 실제로 보내지는 사고를 막는다).
//
// 자격 증명은 seed-firestore.mjs와 같다(GOOGLE_APPLICATION_CREDENTIALS 또는
// scripts/service-account.json). 토큰이나 키 내용은 출력하지 않는다.
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";

const TOPIC = "miya_live";
const __dirname = dirname(fileURLToPath(import.meta.url));

function fail(msg) {
  console.error(msg);
  process.exit(1);
}

function parseArgs(argv) {
  const opts = { scheduled: "false", title: "미야 방송", agoMin: 0, key: null, dryRun: false, yes: false };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    const value = () => {
      const v = argv[i + 1];
      if (v === undefined || v.startsWith("--")) fail(`${a} 에 값이 없다.`);
      i++;
      return v;
    };
    if (a === "--dry-run") opts.dryRun = true;
    else if (a === "--yes") opts.yes = true;
    else if (a === "--scheduled") opts.scheduled = value();
    else if (a === "--title") opts.title = value();
    else if (a === "--ago-min") {
      const v = value();
      if (v.trim() === "") fail("--ago-min 은 0 이상의 숫자여야 한다.");
      opts.agoMin = Number(v);
    }
    else if (a === "--key") opts.key = value();
    else fail(`알 수 없는 인자: ${a}`);
  }
  if (opts.scheduled !== "true" && opts.scheduled !== "false") fail("--scheduled 는 true 또는 false여야 한다.");
  if (!Number.isFinite(opts.agoMin) || opts.agoMin < 0) fail("--ago-min 은 0 이상의 숫자여야 한다.");
  return opts;
}

const opts = parseArgs(process.argv.slice(2));
const now = Date.now();
const message = {
  topic: TOPIC,
  data: {
    type: "live_start",
    liveKey: opts.key ?? `test-${now}`,
    scheduled: opts.scheduled,
    title: opts.title,
    openedAt: String(Math.round(now - opts.agoMin * 60_000)),
  },
  android: { priority: "high", ttl: 600_000 },
};

if (opts.dryRun) {
  console.log("[dry-run] 전송하지 않는다. 보낼 메시지:");
  console.log(JSON.stringify(message, null, 2));
  process.exit(0);
}

// firebase-admin은 실제 전송 때만 불러온다(--dry-run은 npm install 없이도 돈다).
const { initializeApp, cert } = await import("firebase-admin/app");
const { getMessaging } = await import("firebase-admin/messaging");

const keyPath = process.env.GOOGLE_APPLICATION_CREDENTIALS || join(__dirname, "service-account.json");
const serviceAccount = JSON.parse(readFileSync(keyPath, "utf8"));
initializeApp({ credential: cert(serviceAccount) });

console.log(`프로젝트: ${serviceAccount.project_id}`);
console.log(`토픽: ${TOPIC} (구독한 모든 기기에 간다)`);
console.log("메시지:");
console.log(JSON.stringify(message, null, 2));
if (!opts.yes) {
  console.error("\n전송하지 않았다. 위 내용으로 실제로 보내려면 같은 인자에 --yes를 붙여 다시 실행한다.");
  process.exit(2);
}

const id = await getMessaging().send(message);
console.log(`전송 완료 (project=${serviceAccount.project_id}, topic=${TOPIC}, liveKey=${message.data.liveKey}) messageId=${id}`);
