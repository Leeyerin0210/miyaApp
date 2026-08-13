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

/**
 * 재인코딩할 때 짧은 변을 여기까지 줄인다.
 *
 * 긴 변을 기준으로 잡으면 세로 영상이 과하게 뭉개진다. 1080×1920을 긴 변
 * 1280으로 맞추면 폭이 720이 아니라 405가 되어, 전체화면으로 재생할 때 눈에
 * 띄게 흐려진다. 짧은 변을 기준으로 해야 가로·세로가 같은 선예도를 갖는다.
 */
export const SHORT_EDGE_CAP = 720

/** yuv420p는 홀수 변을 받지 못한다. 0으로 떨어지지도 않게 한다. */
const toEven = (value: number) => Math.max(2, Math.round(value / 2) * 2)

/**
 * 재인코딩 목표 해상도.
 *
 * ffmpeg의 scale 표현식으로 같은 계산을 할 수 있지만 쉼표 이스케이프가 까다롭고
 * 틀려도 런타임에야 드러난다. 여기서 숫자로 정해 넘기면 시험할 수 있다.
 *
 * 이미 상한보다 작으면 키우지 않는다 — 늘려 봐야 비트만 쓰고 화질은 그대로다.
 * 크기를 못 읽었으면 상한 정사각으로 떨어진다. 인코딩을 포기하는 것보다 낫다.
 */
export function encodeSize(
  videoWidth: number,
  videoHeight: number,
): { width: number; height: number } {
  if (videoWidth <= 0 || videoHeight <= 0) {
    return { width: SHORT_EDGE_CAP, height: SHORT_EDGE_CAP }
  }

  const shortEdge = Math.min(videoWidth, videoHeight)
  if (shortEdge <= SHORT_EDGE_CAP) {
    return { width: toEven(videoWidth), height: toEven(videoHeight) }
  }

  const scale = SHORT_EDGE_CAP / shortEdge
  return { width: toEven(videoWidth * scale), height: toEven(videoHeight * scale) }
}
