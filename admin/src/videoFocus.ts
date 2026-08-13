/**
 * 알람 영상의 초점과 자르기 판정.
 *
 * 앱은 영상을 늘리지 않고 화면을 덮을 만큼 키운 뒤 잘라낸다. 어느 부분이
 * 남을지를 여기서 고르는 초점이 정한다.
 *
 * 판정 부분만 순수 함수로 떼어 둔 이유는 단위 테스트를 위해서다. 실제 자르기는
 * ffmpeg.wasm에 기대므로 브라우저에서만 돈다(videoTrim.ts).
 */

/** 앱의 VideoAlarmLimits.MAX_DURATION_SEC와 같은 값이어야 한다. */
export const MAX_DURATION_SEC = 30

/**
 * 가늠자로 쓸 가장 세로로 긴 기기 비율(폭/높이). 펼친 플립이 9:22쯤이다.
 * 여기서 잘리지 않으면 다른 기기에서도 잘리지 않는다.
 */
export const NARROWEST_ASPECT = 9 / 22

export interface Focus {
  x: number
  y: number
}

export interface Rect {
  x: number
  y: number
  width: number
  height: number
}

const clamp01 = (value: number) => Math.min(1, Math.max(0, value))

/**
 * 미리보기 안의 클릭 좌표를 0~1 비율로 옮긴다.
 *
 * 비율로 두는 이유는 미리보기 크기와 실제 영상 크기가 다르기 때문이다.
 * 요소가 아직 렌더되지 않아 크기가 0이면 가운데로 떨어진다.
 */
export function toFocus(
  clickX: number,
  clickY: number,
  elementWidth: number,
  elementHeight: number,
): Focus {
  if (elementWidth <= 0 || elementHeight <= 0) return { x: 0.5, y: 0.5 }
  return {
    x: clamp01(clickX / elementWidth),
    y: clamp01(clickY / elementHeight),
  }
}

/**
 * 가장 좁은 기기에서 실제로 보일 범위. 미리보기 위에 겹쳐 그린다.
 *
 * 앱의 placeVideo와 같은 규칙이다 — 창을 초점에 맞추되, 영상 밖으로 나가지
 * 않도록 안쪽으로 당긴다. 그래서 가장자리에 초점을 찍으면 창이 변에 붙는다.
 */
export function guideRect(videoWidth: number, videoHeight: number, focus: Focus): Rect {
  if (videoWidth <= 0 || videoHeight <= 0) return { x: 0, y: 0, width: 0, height: 0 }

  // 창을 영상 안에 넣는 가장 큰 크기. 영상이 창보다 가로로 넓으면 높이가,
  // 세로로 길면 폭이 한계가 된다.
  const width = Math.min(videoWidth, videoHeight * NARROWEST_ASPECT)
  const height = Math.min(videoHeight, videoWidth / NARROWEST_ASPECT)

  return {
    x: Math.min(Math.max(focus.x * videoWidth - width / 2, 0), videoWidth - width),
    y: Math.min(Math.max(focus.y * videoHeight - height / 2, 0), videoHeight - height),
    width,
    height,
  }
}

/** 자르기가 필요한 길이인가. */
export function needsTrim(durationSec: number): boolean {
  return durationSec > MAX_DURATION_SEC
}

/** 시작 지점 슬라이더의 최댓값. 여기서 시작해도 30초가 남는다. */
export function maxTrimStartSec(durationSec: number): number {
  return Math.max(0, Math.floor(durationSec - MAX_DURATION_SEC))
}
