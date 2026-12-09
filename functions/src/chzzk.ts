import type { FetchResult } from "./liveState.js";

const BASE = "https://api.chzzk.naver.com";
const TIMEOUT_MS = 10_000;
// 일반 브라우저로 위장하지 않고 정체를 밝힌다.
const HEADERS = { "User-Agent": "miya-live-check/1.0" };

async function getJson(fetchImpl: typeof fetch, url: string): Promise<any> {
  const res = await fetchImpl(url, { headers: HEADERS, signal: AbortSignal.timeout(TIMEOUT_MS) });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  const body: any = await res.json();
  // HTTP는 200이어도 본문 code로 오류를 알리는 경우를 막는다.
  if (body?.code !== 200) throw new Error(`code ${body?.code}`);
  return body;
}

// 제목은 부가 정보다. 실패해도 방송 중이라는 사실은 유지해야 알림이 누락되지 않는다.
async function fetchTitle(fetchImpl: typeof fetch, channelId: string): Promise<string> {
  try {
    const body = await getJson(fetchImpl, `${BASE}/polling/v2/channels/${channelId}/live-status`);
    const title = body?.content?.liveTitle;
    return typeof title === "string" ? title : "";
  } catch {
    return "";
  }
}

/** 치지직 방송 상태를 조회한다. 절대 throw하지 않는다. */
export async function fetchLiveStatus(channelId: string, fetchImpl: typeof fetch = fetch): Promise<FetchResult> {
  try {
    const body = await getJson(fetchImpl, `${BASE}/service/v1/channels/${channelId}`);
    const openLive = body?.content?.openLive;
    if (typeof openLive !== "boolean") return { ok: false, reason: "unexpected response shape" };
    if (!openLive) return { ok: true, status: "CLOSE", liveTitle: "" };
    return { ok: true, status: "OPEN", liveTitle: await fetchTitle(fetchImpl, channelId) };
  } catch (e) {
    return { ok: false, reason: e instanceof Error ? e.message : String(e) };
  }
}
