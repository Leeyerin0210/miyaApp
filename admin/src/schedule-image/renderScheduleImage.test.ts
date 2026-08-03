import { describe, expect, test } from 'vitest'
import {
  DATE_RANGE_FIT_WIDTH, cardFitWidth, drawFitted, fitFontSize, type TextBox,
} from './renderScheduleImage'
import positions from './assets/positions.json'

/**
 * 커밋된 폰트 파일(BMJUA_otf.otf)의 advance width로 직접 잰 폭. 단위는 em이다
 * (글자 크기가 1px일 때의 폭). jsdom에는 캔버스 글자 측정이 없어서 실측값을 표로 든다.
 * 여기 없는 문자열은 "글자 하나당 글자 크기의 절반"으로 어림한다.
 */
const EM_WIDTH: Record<string, number> = {
  'PM 08:00': 4.176,              // 18.75px에서 78.3px
  '미야미야 진짜일함': 6.754,      // 33.33px에서 225.1px
  '시청자 참여 마인크래프트': 9.394, // 33.33px에서 313.1px
  '1~7': 1.647,                   // 20.83px에서 34.3px
  '10/29~11/4': 5.238,            // 20.83px에서 109.1px — 2026~2035년 중 가장 넓은 라벨
}

interface FillCall { text: string; x: number; y: number; size: number }

function fakeCtx() {
  const calls: FillCall[] = []
  let size = 0
  const ctx = {
    fillStyle: '',
    textAlign: '',
    textBaseline: '',
    set font(value: string) { size = Number.parseFloat(value) },
    get font() { return `${size}px x` },
    measureText: (text: string) => ({ width: (EM_WIDTH[text] ?? text.length * 0.5) * size }),
    fillText: (text: string, x: number, y: number) => { calls.push({ text, x, y, size }) },
  }
  return { ctx: ctx as unknown as CanvasRenderingContext2D, calls }
}

const DESIGN_WIDTH = (text: string, size: number) => EM_WIDTH[text] * size

describe('fitFontSize', () => {
  test('넉넉하면 원래 크기를 쓴다', () => {
    expect(fitFontSize(fakeCtx().ctx, '짧음', 'BMJUA', 33, 200)).toBe(33)
  })

  test('넘치면 줄인다', () => {
    // maxWidth를 100으로 두면 절반 하한(16.5)에 걸려서 목표 너비(100)에 못 미친 채
    // 멈춘다 — 그건 "하한 밑으로는 안 줄인다" 테스트가 검증할 몫이라 아래로 따로 있다.
    // 여기서는 하한에 닿기 전에 목표 너비에 맞는 값(150)으로 확인한다.
    const size = fitFontSize(fakeCtx().ctx, '아주아주아주아주긴제목입니다', 'BMJUA', 33, 150)
    expect(size).toBeLessThan(33)
    expect(size * 14 * 0.5).toBeLessThanOrEqual(150)
  })

  test('빈 문자열은 원래 크기다', () => {
    expect(fitFontSize(fakeCtx().ctx, '', 'BMJUA', 33, 100)).toBe(33)
  })

  test('아무리 길어도 원래 크기의 절반 밑으로는 안 줄인다', () => {
    const size = fitFontSize(fakeCtx().ctx, '가'.repeat(200), 'BMJUA', 33, 50)
    expect(size).toBeGreaterThanOrEqual(16.5)
  })
})

const DAYS = Object.keys(positions.cards) as (keyof typeof positions.cards)[]

describe('cardFitWidth', () => {
  test('제목 기준 폭이 요일마다 거의 같다', () => {
    // 이것이 이 함수가 있는 이유다. 기록된 제목 상자 폭은 169~237로 요일마다 40%
    // 차이가 났고(샘플 문구의 잉크 폭이라서), 같은 제목이 화요일에는 원래 크기로
    // 목요일에는 75%로 나왔다.
    const widths = DAYS.map((day) => cardFitWidth(positions.cards[day], positions.cards[day].title))
    expect(Math.max(...widths) - Math.min(...widths)).toBeLessThan(8)
  })

  test('실제 제목이 어느 요일에서도 원래 크기로 들어간다', () => {
    const title = '미야미야 진짜일함'
    for (const day of DAYS) {
      const box = positions.cards[day].title
      expect(cardFitWidth(positions.cards[day], box))
        .toBeGreaterThanOrEqual(DESIGN_WIDTH(title, box.size))
    }
  })

  test('시간 칸은 오른쪽으로 치우쳐 있어 좁지만 PM 08:00은 들어간다', () => {
    for (const day of DAYS) {
      const box = positions.cards[day].time
      const fit = cardFitWidth(positions.cards[day], box)
      // 카드 한가운데였다면 237쯤 나온다. 시간은 중심이 54px쯤 오른쪽이라 그 절반이다.
      expect(fit).toBeLessThan(140)
      expect(fit).toBeGreaterThanOrEqual(DESIGN_WIDTH('PM 08:00', box.size))
    }
  })

  test('기준 폭까지 채워도 글자가 카드를 벗어나지 않는다', () => {
    for (const day of DAYS) {
      const card = positions.cards[day]
      for (const box of [card.title, card.subtitle, card.time]) {
        const centerX = box.x + box.w / 2
        const half = cardFitWidth(card, box) / 2
        expect(centerX - half).toBeGreaterThanOrEqual(card.x)
        expect(centerX + half).toBeLessThanOrEqual(card.x + card.w)
      }
    }
  })
})

describe('drawFitted', () => {
  const specOf = (box: TextBox, maxWidth: number) =>
    ({ centerX: box.x + box.w / 2, top: box.y, maxWidth, size: box.size, color: box.color })

  test('카드에서 구한 기준 폭이면 시간이 줄지 않는다', () => {
    const card = positions.cards.mon
    const { ctx, calls } = fakeCtx()
    const shrunk = drawFitted(ctx, 'PM 08:00', specOf(card.time, cardFitWidth(card, card.time)), 'BMJUA')
    expect(shrunk).toBe(false)
    expect(calls[0].size).toBe(card.time.size)
  })

  test('기록된 상자 폭을 그대로 쓰면 시간이 줄어든다 — 고치기 전 동작', () => {
    // 이 줄이 있어야 위 테스트가 무엇을 막고 있는지 남는다. 78.3px짜리 "PM 08:00"이
    // 75px 상자에 안 들어가서, 사실상 매번 "줄였다" 경고가 떴다.
    const card = positions.cards.mon
    const { ctx } = fakeCtx()
    expect(drawFitted(ctx, 'PM 08:00', specOf(card.time, card.time.w), 'BMJUA')).toBe(true)
  })

  test('가운데는 기록된 상자의 중심을 그대로 쓴다', () => {
    const card = positions.cards.sun
    const { ctx, calls } = fakeCtx()
    drawFitted(ctx, '미야미야 진짜일함', specOf(card.title, cardFitWidth(card, card.title)), 'BMJUA')
    expect(calls[0].x).toBe(card.title.x + card.title.w / 2)
  })

  test('기준선은 상자 위쪽에서 글자 크기만큼 내린다', () => {
    const card = positions.cards.mon
    const { ctx, calls } = fakeCtx()
    drawFitted(ctx, '미야미야 진짜일함', specOf(card.title, cardFitWidth(card, card.title)), 'BMJUA')
    expect(calls[0].y).toBe(card.title.y + calls[0].size)
  })

  test('정말로 넘치는 문구는 줄이고 true를 돌려준다', () => {
    const card = positions.cards.mon
    const { ctx, calls } = fakeCtx()
    expect(drawFitted(ctx, '시청자 참여 마인크래프트', specOf(card.title, cardFitWidth(card, card.title)), 'BMJUA'))
      .toBe(true)
    expect(calls[0].size).toBeLessThan(card.title.size)
  })

  test('빈 문자열은 그리지 않고 false다', () => {
    const card = positions.cards.mon
    const { ctx, calls } = fakeCtx()
    expect(drawFitted(ctx, '', specOf(card.title, cardFitWidth(card, card.title)), 'BMJUA')).toBe(false)
    expect(calls).toHaveLength(0)
  })

  test('날짜 범위는 영수증 날짜칸 폭으로 잰다', () => {
    const box = positions.dateRange as TextBox
    const short = fakeCtx()
    expect(drawFitted(short.ctx, '1~7', specOf(box, DATE_RANGE_FIT_WIDTH), 'BMJUA')).toBe(false)

    // 달을 넘는 주는 칸보다 넓어서 줄어든다. 다만 8%쯤이라 읽는 데 지장이 없다 —
    // 장식과 겹치게 두느니 이만큼 줄이는 편이 낫다.
    const long = fakeCtx()
    expect(drawFitted(long.ctx, '10/29~11/4', specOf(box, DATE_RANGE_FIT_WIDTH), 'BMJUA')).toBe(true)
    expect(long.calls[0].size).toBeGreaterThan(box.size * 0.85)
    expect(DESIGN_WIDTH('10/29~11/4', long.calls[0].size)).toBeLessThanOrEqual(DATE_RANGE_FIT_WIDTH)
  })

  test('기록된 상자 폭(34)으로는 달을 넘는 주를 하한까지 줄여도 못 담는다 — 고치기 전 동작', () => {
    const box = positions.dateRange as TextBox
    const { ctx, calls } = fakeCtx()
    expect(drawFitted(ctx, '10/29~11/4', specOf(box, box.w), 'BMJUA')).toBe(true)
    expect(calls[0].size).toBe(box.size / 2)
    expect(DESIGN_WIDTH('10/29~11/4', calls[0].size)).toBeGreaterThan(box.w)
  })
})
