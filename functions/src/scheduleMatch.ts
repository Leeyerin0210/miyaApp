export interface ScheduleDoc {
  date: string; // "yyyy-MM-dd", KST
  startTime?: string; // "HH:mm", KST
  title: string;
}

const MIN = 60_000;
// 편성 시작 시각이 [지금-60분, 지금+30분] 안이면 "지금 방송과 관련된 편성표"로 본다.
const PAST_WINDOW_MS = 60 * MIN;
const FUTURE_WINDOW_MS = 30 * MIN;

export function findScheduleNear(schedules: ScheduleDoc[], nowMs: number): ScheduleDoc | null {
  let best: ScheduleDoc | null = null;
  let bestGap = Infinity;
  for (const s of schedules) {
    if (!s.startTime) continue; // 시간 미정은 판정 불가
    // 서버(UTC)와 무관하게 KST로 해석한다. KST는 서머타임이 없어 +09:00 고정이면 충분하다.
    const startMs = Date.parse(`${s.date}T${s.startTime}:00+09:00`);
    if (Number.isNaN(startMs)) continue;
    const diff = startMs - nowMs;
    if (diff < -PAST_WINDOW_MS || diff > FUTURE_WINDOW_MS) continue;
    if (Math.abs(diff) < bestGap) {
      best = s;
      bestGap = Math.abs(diff);
    }
  }
  return best;
}
