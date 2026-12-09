// 방송 시작 푸시 테스트 전송 스크립트
//
// 운영 서버(functions/src/index.ts)가 보내는 것과 같은 data-only 메시지를
// `miya_live` 토픽으로 보낸다. **실제 프로젝트에 보내면 토픽을 구독한 모든
// 기기에 알림이 간다.** 먼저 --dry-run으로 메시지만 확인할 것.
//
// 사용법
// ------
//   node send-test-live.mjs --dry-run                       # 메시지만 출력, 전송 안 함
//   node send-test-live.mjs --scheduled true --title "게임 방송"
//   node send-test-live.mjs --ago-min 12                    # openedAt을 12분 전으로(10분 신선도 규칙 확인)
//   node send-test-live.mjs --key my-fixed-key              # liveKey 고정(중복 억제 확인)
//
// 인자: --scheduled true|false (기본 false) · --title "..." · --ago-min N (기본 0)
//       --key <liveKey> (기본 test-<현재 ms>) · --dry-run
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
  const opts = { scheduled: "false", title: "미야 방송", agoMin: 0, key: null, dryRun: false };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    const value = () => {
      if (i + 1 >= argv.length) fail(`${a} 에 값이 없다.`);
      return argv[++i];
    };
    if (a === "--dry-run") opts.dryRun = true;
    else if (a === "--scheduled") opts.scheduled = value();
    else if (a === "--title") opts.title = value();
    else if (a === "--ago-min") opts.agoMin = Number(value());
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

const id = await getMessaging().send(message);
console.log(`전송 완료 (project=${serviceAccount.project_id}, topic=${TOPIC}, liveKey=${message.data.liveKey}) messageId=${id}`);
