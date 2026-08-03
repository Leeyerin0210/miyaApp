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

export interface ArtPlacement { x: number; y: number; scale: number }

export interface RenderInput {
  model: WeekModel
  greeting: string
  dateRange: string
  pictureBy: string
  /** 인사말 글자 크기. 화면 슬라이더가 정한다. 기본값은 [GREETING_SIZE_DEFAULT]. */
  greetingSize: number
  art: HTMLImageElement | null
  artPlacement: ArtPlacement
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

export interface RenderResult {
  canvas: HTMLCanvasElement
  /** 칸을 넘겨 글자를 줄인 항목 이름. 화면이 그대로 보여 준다. */
  shrunk: string[]
}

export async function renderScheduleImage(input: RenderInput): Promise<RenderResult> {
  const { model, greeting, greetingSize, dateRange, pictureBy, art, artPlacement } = input
  const canvas = document.createElement('canvas')
  canvas.width = positions.canvas.width
  canvas.height = positions.canvas.height
  const ctx = canvas.getContext('2d')
  if (!ctx) throw new Error('캔버스 컨텍스트를 못 얻었다')

  const [baseImg, overlayImg, receiptImg] = await Promise.all(
    [base, overlay, receipt].map(loadImage))

  ctx.drawImage(baseImg, 0, 0)

  // 아트는 multiply로 얹힌다. 배경 그러데이션이 아트를 왼쪽으로 어둡게 녹이는
  // 역할을 하므로, 이 합성 모드를 빼면 그림이 전혀 달라진다.
  // scale이 0이면 drawImage가 크기 0 이미지를 거부해 던질 수 있다 — 그때도
  // 캔버스 상태(globalCompositeOperation)가 multiply에 남지 않도록 finally로 되돌린다.
  if (art) {
    ctx.globalCompositeOperation = 'multiply'
    try {
      ctx.drawImage(art, artPlacement.x, artPlacement.y,
        art.width * artPlacement.scale, art.height * artPlacement.scale)
    } finally {
      ctx.globalCompositeOperation = 'source-over'
    }
  }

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
  // 줄 간격은 크기에 비례해 늘린다 — 글자만 키우면 줄끼리 붙는다.
  const g = positions.greeting
  const lineHeight = GREETING_LINE_HEIGHT * (greetingSize / GREETING_SIZE_DEFAULT)
  greeting.split('\n').forEach((line, i) => {
    const spec = specOf({ ...g, y: g.y + i * lineHeight, size: greetingSize })
    if (drawFitted(ctx, line, spec, 'SBAggroL')) {
      shrunk.push(`인사말 ${i + 1}번째 줄`)
    }
  })

  return { canvas, shrunk }
}
