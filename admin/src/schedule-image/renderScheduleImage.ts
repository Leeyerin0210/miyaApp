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

export interface ArtPlacement { x: number; y: number; scale: number }

export interface RenderInput {
  model: WeekModel
  greeting: string
  dateRange: string
  pictureBy: string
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
  return size
}

/** 그리고, 칸을 넘겨 줄였으면 true를 돌려준다. */
function drawFitted(
  ctx: CanvasRenderingContext2D,
  text: string,
  box: { x: number; y: number; w: number; size: number; color: string },
  family: string,
): boolean {
  if (!text) return false
  const size = fitFontSize(ctx, text, family, box.size, box.w)
  ctx.font = `${size}px ${family}`
  ctx.fillStyle = box.color
  ctx.textAlign = 'center'
  ctx.textBaseline = 'alphabetic'
  // PSD 좌표는 텍스트 상자의 좌상단이다. 세로 기준선을 글자 크기만큼 내린다.
  ctx.fillText(text, box.x + box.w / 2, box.y + size)
  return size < box.size
}

export interface RenderResult {
  canvas: HTMLCanvasElement
  /** 칸을 넘겨 글자를 줄인 항목 이름. 화면이 그대로 보여 준다. */
  shrunk: string[]
}

export async function renderScheduleImage(input: RenderInput): Promise<RenderResult> {
  const { model, greeting, dateRange, pictureBy, art, artPlacement } = input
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
    if (drawFitted(ctx, card.title, box.title, 'BMJUA')) shrunk.push(`${DAY_LABEL[card.day]} 제목`)
    if (drawFitted(ctx, card.subtitle, box.subtitle, 'BMJUA')) shrunk.push(`${DAY_LABEL[card.day]} 부제`)
    if (drawFitted(ctx, card.time, box.time, 'BMJUA')) shrunk.push(`${DAY_LABEL[card.day]} 시간`)
  })

  ctx.drawImage(receiptImg, positions.receipt.x, positions.receipt.y)

  if (drawFitted(ctx, dateRange, positions.dateRange, 'BMJUA')) shrunk.push('날짜 범위')
  if (drawFitted(ctx, pictureBy, positions.pictureBy, 'BlackHanSans')) shrunk.push('PICTURE BY')

  // 인사말은 여러 줄이다. 줄바꿈은 사용자가 넣은 그대로 따른다.
  const g = positions.greeting
  greeting.split('\n').forEach((line, i) => {
    if (drawFitted(ctx, line, { ...g, y: g.y + i * g.lineHeight }, 'SBAggroL')) {
      shrunk.push(`인사말 ${i + 1}번째 줄`)
    }
  })

  return { canvas, shrunk }
}
