import { DAY_LABEL, type DayKey, type WeekModel } from './buildWeekModel'
import positions from './assets/positions.json'

import base from './assets/base.png'
import overlay from './assets/overlay.png'
import receipt from './assets/receipt.png'

import cardMonOn from './assets/card-mon-on.png'
import cardMonOff from './assets/card-mon-off.png'
import cardTueOn from './assets/card-tue-on.png'
import cardTueOff from './assets/card-tue-off.png'
import cardWedOn from './assets/card-wed-on.png'
import cardWedOff from './assets/card-wed-off.png'
import cardThuOn from './assets/card-thu-on.png'
import cardThuOff from './assets/card-thu-off.png'
import cardFriOn from './assets/card-fri-on.png'
import cardFriOff from './assets/card-fri-off.png'
import cardSatOn from './assets/card-sat-on.png'
import cardSatOff from './assets/card-sat-off.png'
import cardSunOn from './assets/card-sun-on.png'
import cardSunOff from './assets/card-sun-off.png'

const CARD_SRC: Record<DayKey, { on: string; off: string }> = {
  mon: { on: cardMonOn, off: cardMonOff },
  tue: { on: cardTueOn, off: cardTueOff },
  wed: { on: cardWedOn, off: cardWedOff },
  thu: { on: cardThuOn, off: cardThuOff },
  fri: { on: cardFriOn, off: cardFriOff },
  sat: { on: cardSatOn, off: cardSatOff },
  sun: { on: cardSunOn, off: cardSunOff },
}

/**
 * 카드 안쪽 좌우 여백.
 *
 * positions.json의 텍스트 상자 폭(w)은 "쓸 수 있는 폭"이 아니라 디자이너가 PSD에
 * 실제로 쳐 넣은 샘플 문구의 잉크 폭이다. 그대로 기준으로 삼으면 같은 제목이
 * 화요일(상자 237)에는 원래 크기로, 목요일(상자 169)에는 75%로 나온다.
 *
 * 카드는 어느 요일이든 269px이고 샘플 제목 상자 중 가장 넓은 것이 237px(화요일)이다.
 * 269 - 237 = 32 — 좌우 16px씩이 디자인이 의도한 여백으로 보인다.
 */
const CARD_TEXT_INSET = 16

/**
 * 날짜 범위 글자가 쓸 수 있는 폭.
 *
 * 날짜칸은 영수증 그림(receipt.png)에 인쇄돼 있어 PSD 좌표로는 잴 수 없다 —
 * positions.dateRange.w(34)는 샘플 문구 "1~7"의 잉크 폭일 뿐이라 못 쓴다. 그래서
 * receipt.png의 픽셀을 직접 훑어 칸 좌우 장식 사이의 빈 자리를 쟀다: 캔버스
 * x 234~333, 즉 100px이고 가운데가 283.5라 기록된 상자 중심(283)과 맞아떨어진다.
 *
 * 달을 넘는 주의 라벨("10/29~11/4" 109.1px)은 이 폭을 넘어 8%쯤 줄어든다. 장식과
 * 겹치느니 조금 줄어드는 편이 낫다. 그림에서 잰 값이라 눈으로 한 번 확인이 필요하다.
 */
export const DATE_RANGE_FIT_WIDTH = 100

/**
 * 인사말 글자 크기와 줄 간격.
 *
 * positions.json이 기록한 값(23.33px / 41px)을 그대로 쓰면 원본보다 눈에 띄게 작다.
 * 그 텍스트 레이어에는 변형이 걸려 있어서 ag-psd가 변형 전 크기를 돌려준다 —
 * 카드나 날짜칸과 달리 이 레이어만 그렇다.
 *
 * 그래서 원본 PNG의 픽셀을 직접 쟀다: 세 줄의 잉크 높이가 각각 29·30·29px이고
 * 줄 간격(윗변 기준)이 39·40px이었다. 잉크 높이 29.5px을 내려면 글자 크기가
 * 33px쯤이어야 한다.
 *
 * 화면에서 슬라이더로 조절할 수 있으니 이 값은 시작점일 뿐이다.
 */
export const GREETING_SIZE_DEFAULT = 33
export const GREETING_LINE_HEIGHT = 39.5

/** 인사말이 쓰는 폰트. */
const GREETING_FONT = 'SBAggroL'

/**
 * 인사말이 쓸 수 있는 폭.
 *
 * 날짜칸과 같은 이유로 기록된 상자 폭(266)을 못 쓴다 — 그건 PSD 샘플 문구의 잉크
 * 폭일 뿐이다. 게다가 그 값은 크기가 23.33px이던 시절의 폭이라, 실측해서 33px로
 * 올린 지금은 기본 인사말 둘째 줄("요즘 멘헤라가 너무" 263.0px)이 이미 한계선에
 * 3px 남기고 붙는다. 조금만 긴 문구를 넣거나 슬라이더를 올리면 곧바로 줄어든다.
 *
 * 그래서 receipt.png의 픽셀을 훑었다. 인사말이 놓인 줄(캔버스 y 56~175)에서
 * 영수증은 캔버스 x 80~488이 장식 없는 분홍 띠다. 인사말 중심(286)에서 가까운
 * 쪽 모서리까지가 202px이고, 가운데 정렬이라 좌우로 같이 자라므로 404px이 열려
 * 있다. 카드와 같은 여백 16px씩을 빼 372로 잡는다.
 *
 * 그림에서 잰 값이라 눈으로 한 번 확인이 필요하다(DATE_RANGE_FIT_WIDTH와 같다).
 */
export const GREETING_FIT_WIDTH = 372

/**
 * 인사말이 쓸 수 있는 세로 높이.
 *
 * 같은 방식으로 영수증을 세로로 훑었다. 인사말 좌우 범위 안에서 인쇄물이 처음
 * 나오는 줄이 캔버스 y=199다. 상자 위쪽(56)에서 그 앞줄까지가 142px이다.
 *
 * 이 한계가 없으면 슬라이더를 끝까지 올렸을 때 마지막 줄이 영수증 인쇄물 위로
 * 올라탄다. 폭만 보면 46px까지 열리지만 세 줄이면 43px에서 바닥에 닿는다.
 */
export const GREETING_FIT_HEIGHT = 199 - 1 - positions.greeting.y

/**
 * 글자 크기 대비 잉크 높이. 원본 PNG에서 33px 인사말의 잉크가 29.5px이었다
 * (GREETING_SIZE_DEFAULT 주석에서 잰 값과 같다).
 */
const GREETING_INK_RATIO = 29.5 / GREETING_SIZE_DEFAULT

/**
 * 인사말 여러 줄을 한 덩어리로 맞춘다. 쓸 크기와 줄 간격을 돌려준다.
 *
 * 줄마다 따로 맞추면 두 가지가 어긋난다.
 *
 * 하나, 한 인사말 안에서 줄마다 글자 크기가 달라진다. 짧은 줄은 33px로 남고 긴
 * 줄만 24px로 줄어드는데, 사람 눈에는 한 문단이라 크기가 들쭉날쭉해 보인다.
 *
 * 둘, 줄 간격을 "요청한 크기"에서 뽑으면 글자와 따로 논다. 글자는 상자 폭에 막혀
 * 안 커지는데 간격만 요청한 만큼 벌어진다 — 슬라이더를 50으로 올리면 간격은 1.5배가
 * 되지만 폭에 걸린 줄은 그대로다. 핸드폰에서 미리보기가 작아 크기를 올렸다가
 * "글자는 그대로인데 위아래만 엄청 벌어진" 것이 이것이다.
 *
 * 그래서 모든 줄이 들어가는 크기 하나를 구하고, 줄 간격을 그 크기에서 뽑는다.
 * 폭뿐 아니라 세로도 본다 — 줄이 늘거나 크기를 올리면 마지막 줄이 영수증 인쇄물
 * 위로 올라타기 때문이다(GREETING_FIT_HEIGHT 주석 참고).
 */
export function layoutGreeting(
  ctx: CanvasRenderingContext2D,
  lines: string[],
  requestedSize: number,
  maxWidth: number,
): { size: number; lineHeight: number } {
  // 마지막 줄 잉크 아랫변 = (줄 수 - 1) × 줄 간격 + 잉크 높이. 둘 다 글자 크기에
  // 비례하므로, 이 합이 쓸 수 있는 높이를 넘지 않는 최대 크기를 바로 풀 수 있다.
  const perSize = (lines.length - 1) * (GREETING_LINE_HEIGHT / GREETING_SIZE_DEFAULT)
    + GREETING_INK_RATIO
  // 0.5px 단위로 내림한다. fitFontSize가 움직이는 폭과 같고, 나눗셈이 남기는
  // 부동소수 찌꺼기로 한계선을 머리카락만큼 넘는 일도 없앤다.
  const fitsHeight = Math.floor((GREETING_FIT_HEIGHT / perSize) * 2) / 2
  const ceiling = Math.min(requestedSize, fitsHeight)
  // 빈 줄은 fitFontSize가 받은 크기를 그대로 돌려주므로 덩어리 크기를 끌어내리지 않는다.
  const size = lines.reduce(
    (acc, line) => Math.min(acc, fitFontSize(ctx, line, GREETING_FONT, ceiling, maxWidth)),
    ceiling)
  return { size, lineHeight: GREETING_LINE_HEIGHT * (size / GREETING_SIZE_DEFAULT) }
}

/**
 * 아트 가장자리를 배경으로 녹이는 기본 폭(px)과 슬라이더 최댓값.
 *
 * 사진은 사각형이라, 그냥 얹으면 사진이 끝나는 자리가 칼로 자른 선으로 남는다.
 * 가장자리 알파를 빼면 그 자리가 곧 배경색이 되므로 저절로 녹아든다 — PSD에서
 * 레이어에 그라데이션 마스크를 씌우던 것과 같다.
 */
export const ART_FEATHER_DEFAULT = 160
export const ART_FEATHER_MAX = 600

/**
 * 배경색 기본값과 미리 담아 둔 두 가지.
 *
 * 배경(base.png)은 알파가 없는 불투명 이미지다 — 왼쪽 #191919에서 x 1330쯤부터
 * 순백으로 가는 가로 그러데이션이라, 밑에 색을 깔아 두는 것만으로는 보이지 않는다.
 * 그래서 색을 먼저 칠하고 그 위에 그러데이션을 곱한다. 흰색을 곱하면 아무것도
 * 바뀌지 않으므로 흰 배경은 예전 그림과 픽셀이 같고, 검정을 고르면 오른쪽에
 * 허옇게 뜨던 자리가 통째로 내려앉는다.
 */
export const BACKGROUND_DEFAULT = '#ffffff'
export const BACKGROUND_BLACK = '#000000'

export interface ArtPlacement {
  x: number
  y: number
  scale: number
  /** 가장자리를 흐리는 폭(px). 0이면 예전처럼 자른 듯 끝난다. */
  feather: number
}

/**
 * 한 축의 페더 마스크 정지점. 아트 폭(또는 높이)에 대한 비율 둘을 돌려준다.
 * `head`까지 흐림이 걷히고 `tail`부터 다시 흐려진다.
 *
 * 캔버스 밖으로 나간 가장자리는 흐리지 않는다. 어차피 보이지 않는 자리인데
 * 흐려 두면, 캔버스를 꽉 채우도록 놓은 아트의 위아래가 안쪽에서 옅어져
 * 없던 흰 띠가 생긴다.
 *
 * 페더가 아트 절반보다 크면 절반에서 멈춘다. 양쪽 흐림이 서로를 지나치면
 * 가운데까지 옅어져 아트가 통째로 흐려진다.
 */
export function featherStops(
  start: number, size: number, feather: number, limit: number,
): { head: number; tail: number } {
  const ratio = Math.min(feather, size / 2) / size
  return {
    head: start <= 0 ? 0 : ratio,
    tail: start + size >= limit ? 1 : 1 - ratio,
  }
}

export interface RenderInput {
  model: WeekModel
  greeting: string
  dateRange: string
  pictureBy: string
  /** 인사말 글자 크기. 화면 슬라이더가 정한다. 기본값은 [GREETING_SIZE_DEFAULT]. */
  greetingSize: number
  art: HTMLImageElement | null
  artPlacement: ArtPlacement
  /** 그러데이션 밑에 깔 배경색. 기본값은 [BACKGROUND_DEFAULT]. */
  background: string
}

function loadImage(src: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image()
    img.onload = () => resolve(img)
    img.onerror = () => reject(new Error(`이미지를 불러오지 못했다: ${src}`))
    img.src = src
  })
}

/**
 * 글자가 칸을 넘으면 크기를 줄여 맞춘다.
 *
 * 절반까지만 줄인다. 그보다 작아지면 읽을 수 없어서, 줄이는 것보다 문구를 고치는
 * 편이 낫다 — 호출한 쪽이 줄어든 사실을 화면에 알린다.
 */
export function fitFontSize(
  ctx: CanvasRenderingContext2D,
  text: string,
  family: string,
  baseSize: number,
  maxWidth: number,
): number {
  if (!text) return baseSize
  let size = baseSize
  const floor = baseSize / 2
  ctx.font = `${size}px ${family}`
  while (ctx.measureText(text).width > maxWidth && size > floor) {
    size -= 0.5
    ctx.font = `${size}px ${family}`
  }
  // 0.5씩 내려오다 보면 하한을 한 칸 지나칠 수 있다. baseSize가 33이면 정확히
  // 16.5에 떨어지지만 20.83이면 10.415를 지나 10.33까지 내려간다. 하한은 하한이라야
  // 하므로 여기서 되돌린다.
  return Math.max(size, floor)
}

/** positions.json이 기록한 텍스트 상자. */
export interface TextBox { x: number; y: number; w: number; size: number; color: string }

/**
 * 한 줄을 어디에 얼마나 넓게 그릴지.
 *
 * 가운데(centerX)와 기준 폭(maxWidth)을 따로 받는다. 기록된 상자는 중심은 맞지만
 * (샘플 문구가 칸 가운데에 놓여 있다 — 카드 중심과 2px 안쪽으로 일치한다) 폭은
 * 샘플 문구의 잉크 폭이라 못 믿는다. 둘을 한 상자에서 같이 꺼내 쓰던 것이 문제였다.
 */
export interface TextSpec {
  centerX: number
  /** 상자 위쪽 y(PSD 좌표). 기준선은 여기서 글자 크기만큼 내린다. */
  top: number
  maxWidth: number
  size: number
  color: string
}

/** 기록된 상자 → 그리기 지시. 기준 폭을 주지 않으면 상자 폭을 그대로 쓴다. */
function specOf(box: TextBox, maxWidth: number = box.w): TextSpec {
  return { centerX: box.x + box.w / 2, top: box.y, maxWidth, size: box.size, color: box.color }
}

/**
 * 카드 안에서 그 글자가 좌우로 뻗을 수 있는 최대 폭.
 *
 * 카드 폭(269)에서 여백을 뺀 237을 그냥 주면 안 된다. 시간 칸은 카드 한가운데가
 * 아니라 오른쪽으로 54px쯤 치우쳐 있어서(카드 그림에 인쇄된 아이콘 자리) 237을
 * 주면 긴 시간 문구가 카드 밖으로 나간다. 가운데에서 가까운 쪽 모서리까지 거리의
 * 두 배가 실제로 쓸 수 있는 폭이다 — 가운데 정렬이라 좌우로 같이 자라기 때문이다.
 * 제목·부제는 중심이 카드 중심과 거의 같으므로 이 계산이 231~236을 준다.
 */
export function cardFitWidth(card: { x: number; w: number }, box: TextBox): number {
  const centerX = box.x + box.w / 2
  const left = card.x + CARD_TEXT_INSET
  const right = card.x + card.w - CARD_TEXT_INSET
  return 2 * Math.min(centerX - left, right - centerX)
}

/** 그리고, 칸을 넘겨 줄였으면 true를 돌려준다. */
export function drawFitted(
  ctx: CanvasRenderingContext2D,
  text: string,
  spec: TextSpec,
  family: string,
): boolean {
  if (!text) return false
  const size = fitFontSize(ctx, text, family, spec.size, spec.maxWidth)
  ctx.font = `${size}px ${family}`
  ctx.fillStyle = spec.color
  ctx.textAlign = 'center'
  ctx.textBaseline = 'alphabetic'
  // PSD가 기록한 top은 글자가 실제로 칠해진 영역의 윗변이다(레이어 경계 = 잉크 경계).
  // 그래서 기준선은 top에서 "잉크 높이"만큼 내려야 한다. 글자 크기만큼 내리면
  // 그 차이(글자 크기 - 잉크 높이)만큼 아래로 밀린다 — 검은고딕 20.83px은 잉크가
  // 15px쯤이라 PICTURE BY가 6px 가까이 내려가 보였다.
  //
  // 잉크 높이를 못 재는 환경(테스트의 가짜 컨텍스트, 아주 오래된 브라우저)에서는
  // 예전처럼 글자 크기를 쓴다. 위치가 조금 어긋날 뿐 그리기는 계속돼야 한다.
  const ascent = ctx.measureText(text).actualBoundingBoxAscent
  ctx.fillText(text, spec.centerX, spec.top + (Number.isFinite(ascent) ? ascent : size))
  return size < spec.size
}

/** 한 축에 페더 마스크를 곱한다. 흐릴 자리가 없으면 아무것도 하지 않는다. */
function maskAxis(
  ctx: CanvasRenderingContext2D,
  axis: 'x' | 'y',
  start: number,
  size: number,
  feather: number,
  limit: number,
) {
  const { head, tail } = featherStops(start, size, feather, limit)
  if (head === 0 && tail === 1) return
  const gradient = axis === 'x'
    ? ctx.createLinearGradient(start, 0, start + size, 0)
    : ctx.createLinearGradient(0, start, 0, start + size)
  // 색은 상관없다. destination-in은 알파만 본다.
  if (head > 0) gradient.addColorStop(0, 'rgba(0,0,0,0)')
  gradient.addColorStop(head, 'rgba(0,0,0,1)')
  gradient.addColorStop(tail, 'rgba(0,0,0,1)')
  if (tail < 1) gradient.addColorStop(1, 'rgba(0,0,0,0)')
  ctx.fillStyle = gradient
  ctx.fillRect(0, 0, ctx.canvas.width, ctx.canvas.height)
}

/**
 * 가장자리를 흐린 아트를 따로 그려 돌려준다.
 *
 * 캔버스와 같은 크기로 만든다. 아트를 확대해 놓았을 때 그린 크기대로 만들면
 * 3배짜리 큰 그림에서 캔버스 밖 픽셀까지 들고 있게 된다 — 어차피 잘려 나갈
 * 자리다. 마스크의 그라데이션 좌표는 캔버스 좌표라 이대로 계산이 맞다.
 */
function featherLayer(
  target: HTMLCanvasElement, art: HTMLImageElement, p: ArtPlacement, w: number, h: number,
): HTMLCanvasElement | null {
  const layer = document.createElement('canvas')
  layer.width = target.width
  layer.height = target.height
  const ctx = layer.getContext('2d')
  if (!ctx) return null
  ctx.drawImage(art, p.x, p.y, w, h)
  ctx.globalCompositeOperation = 'destination-in'
  maskAxis(ctx, 'x', p.x, w, p.feather, target.width)
  maskAxis(ctx, 'y', p.y, h, p.feather, target.height)
  return layer
}

/**
 * 아트를 배경 위에 얹는다. 가장자리는 페더로 녹인다.
 *
 * 예전에는 곱셈으로 얹어 배경 그러데이션이 사진을 왼쪽으로 어둡게 녹이게 했다.
 * 배경색을 고를 수 있게 되면서 그 방식은 못 쓴다 — 검은 배경에 곱하면 사진이
 * 통째로 검게 사라진다. 어둡게 녹이는 일은 이제 배경색과 페더가 맡는다.
 */
function drawArt(ctx: CanvasRenderingContext2D, art: HTMLImageElement, p: ArtPlacement) {
  const w = art.width * p.scale
  const h = art.height * p.scale
  // scale이 0이면 drawImage가 크기 0 이미지를 거부해 던진다.
  if (!(w > 0) || !(h > 0)) return
  const layer = p.feather > 0 ? featherLayer(ctx.canvas, art, p, w, h) : null
  if (layer) ctx.drawImage(layer, 0, 0)
  else ctx.drawImage(art, p.x, p.y, w, h)
}

export interface RenderResult {
  canvas: HTMLCanvasElement
  /** 칸을 넘겨 글자를 줄인 항목 이름. 화면이 그대로 보여 준다. */
  shrunk: string[]
}

export async function renderScheduleImage(input: RenderInput): Promise<RenderResult> {
  const {
    model, greeting, greetingSize, dateRange, pictureBy, art, artPlacement, background,
  } = input
  const canvas = document.createElement('canvas')
  canvas.width = positions.canvas.width
  canvas.height = positions.canvas.height
  const ctx = canvas.getContext('2d')
  if (!ctx) throw new Error('캔버스 컨텍스트를 못 얻었다')

  const [baseImg, overlayImg, receiptImg] = await Promise.all(
    [base, overlay, receipt].map(loadImage))

  // 배경색을 칠하고 그 위에 그러데이션을 곱한다(BACKGROUND_DEFAULT 주석 참고).
  ctx.fillStyle = background
  ctx.fillRect(0, 0, canvas.width, canvas.height)
  ctx.globalCompositeOperation = 'multiply'
  try {
    ctx.drawImage(baseImg, 0, 0)
  } finally {
    // 던지더라도 캔버스 상태가 multiply에 남지 않게 되돌린다. 남으면 그 뒤에
    // 그리는 사진과 카드와 글자까지 배경과 곱해져 전혀 다른 그림이 된다.
    ctx.globalCompositeOperation = 'source-over'
  }

  if (art) drawArt(ctx, art, artPlacement)

  ctx.drawImage(overlayImg, positions.overlay.x, positions.overlay.y)

  const shrunk: string[] = []

  // 카드 7장을 순서대로 기다리면 지연이 쌓인다. 서로 의존하지 않으니 먼저 다 같이 불러온다.
  const cardImages = await Promise.all(
    model.cards.map((card) => loadImage(card.on ? CARD_SRC[card.day].on : CARD_SRC[card.day].off)))

  model.cards.forEach((card, i) => {
    const box = positions.cards[card.day]
    ctx.drawImage(cardImages[i], box.x, box.y)
    if (!card.on) return
    // 세 줄 모두 기준 폭을 카드에서 구한다 — 기록된 상자 폭은 샘플 문구의 잉크 폭이다.
    const draw = (text: string, textBox: TextBox) =>
      drawFitted(ctx, text, specOf(textBox, cardFitWidth(box, textBox)), 'BMJUA')
    if (draw(card.title, box.title)) shrunk.push(`${DAY_LABEL[card.day]} 제목`)
    if (draw(card.subtitle, box.subtitle)) shrunk.push(`${DAY_LABEL[card.day]} 부제`)
    if (draw(card.time, box.time)) shrunk.push(`${DAY_LABEL[card.day]} 시간`)
  })

  ctx.drawImage(receiptImg, positions.receipt.x, positions.receipt.y)

  if (drawFitted(ctx, dateRange, specOf(positions.dateRange, DATE_RANGE_FIT_WIDTH), 'BMJUA')) {
    shrunk.push('날짜 범위')
  }
  // PICTURE BY와 인사말은 상자 폭을 그대로 쓴다. 이 둘은 PSD의 샘플 문구가 곧 화면의
  // 기본값이라(카드·날짜칸과 달리 자리 채우기용 문구가 아니다) 잉크 폭이 실제로
  // 디자이너가 자리를 잡아 둔 폭이다.
  if (drawFitted(ctx, pictureBy, specOf(positions.pictureBy), 'BlackHanSans')) shrunk.push('PICTURE BY')

  // 인사말은 여러 줄이다. 줄바꿈은 사용자가 넣은 그대로 따른다.
  // 크기와 줄 간격은 positions.json이 아니라 실측값을 쓴다(GREETING_SIZE_DEFAULT 주석 참고).
  // 한 덩어리로 맞춘다 — 줄마다 따로 맞추면 크기가 들쭉날쭉해지고 줄 간격이 글자와
  // 따로 논다(layoutGreeting 주석 참고).
  const g = positions.greeting
  const lines = greeting.split('\n')
  const { size: greetingFitted, lineHeight } =
    layoutGreeting(ctx, lines, greetingSize, GREETING_FIT_WIDTH)
  lines.forEach((line, i) => {
    drawFitted(ctx, line, {
      centerX: g.x + g.w / 2,
      top: g.y + i * lineHeight,
      maxWidth: GREETING_FIT_WIDTH,
      size: greetingFitted,
      color: g.color,
    }, GREETING_FONT)
  })
  // 줄마다 알리지 않는다. 덩어리 하나로 맞췄으니 줄어들면 다 같이 줄어든다.
  if (greetingFitted < greetingSize) shrunk.push('인사말')

  return { canvas, shrunk }
}
