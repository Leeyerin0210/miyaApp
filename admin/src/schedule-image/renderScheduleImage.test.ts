import { describe, expect, test } from 'vitest'
import {
  DATE_RANGE_FIT_WIDTH, GREETING_FIT_HEIGHT, GREETING_FIT_WIDTH, GREETING_LINE_HEIGHT,
  GREETING_SIZE_DEFAULT, cardFitWidth, drawFitted, featherStops, fitFontSize, layoutGreeting,
  type TextBox,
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
  // 인사말은 SBAggroL.ttf의 advance width로 쟀다. 앞 세 줄이 화면의 기본 인사말이다.
  '미야 잉간 조아!': 6.280,        // 33px에서 207.2px
  '요즘 멘헤라가 너무': 7.970,      // 33px에서 263.0px — 기본 인사말 중 가장 넓은 줄
  '심해서 미안해!': 6.090,         // 33px에서 201.0px
  '오늘도 좋은 하루 보내세요': 10.960, // 33px에서 361.7px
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

describe('featherStops', () => {
  const CANVAS = positions.canvas.width

  test('캔버스 안쪽 가장자리는 페더 폭만큼 흐린다', () => {
    // 아트를 오른쪽 끝까지 민 자리 — 이 화면의 문제였다. 왼쪽 경계만 배경 위에
    // 드러나 있으므로 그쪽만 흐리고, 캔버스 끝에 닿은 오른쪽은 그대로 둔다.
    expect(featherStops(920, 1000, 200, CANVAS)).toEqual({ head: 0.2, tail: 1 })
  })

  test('캔버스 밖으로 나간 가장자리는 흐리지 않는다', () => {
    // 캔버스를 꽉 채운 아트. 네 변이 모두 밖이라 흐릴 자리가 없다 — 흐렸다면
    // 아트 위아래 안쪽이 옅어져 없던 흰 띠가 생긴다.
    expect(featherStops(0, CANVAS, 200, CANVAS)).toEqual({ head: 0, tail: 1 })
    expect(featherStops(-300, 2400, 200, CANVAS)).toEqual({ head: 0, tail: 1 })
  })

  test('양쪽이 다 안쪽이면 양쪽을 흐린다', () => {
    expect(featherStops(400, 1000, 100, CANVAS)).toEqual({ head: 0.1, tail: 0.9 })
  })

  test('페더가 아트 절반보다 커도 절반에서 멈춘다', () => {
    // 양쪽 흐림이 서로를 지나치면 가운데까지 옅어져 아트가 통째로 흐려진다.
    const { head, tail } = featherStops(400, 400, 900, CANVAS)
    expect(head).toBe(0.5)
    expect(tail).toBe(0.5)
    expect(head).toBeLessThanOrEqual(tail)
  })

  test('페더가 0이면 흐릴 자리가 없다', () => {
    expect(featherStops(400, 1000, 0, CANVAS)).toEqual({ head: 0, tail: 1 })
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

describe('layoutGreeting', () => {
  const DEFAULT_LINES = ['미야 잉간 조아!', '요즘 멘헤라가 너무', '심해서 미안해!']
  const RATIO = GREETING_LINE_HEIGHT / GREETING_SIZE_DEFAULT

  test('기본 인사말은 기본 크기 그대로, 기록된 줄 간격 그대로다', () => {
    const { size, lineHeight } = layoutGreeting(
      fakeCtx().ctx, DEFAULT_LINES, GREETING_SIZE_DEFAULT, GREETING_FIT_WIDTH)
    expect(size).toBe(GREETING_SIZE_DEFAULT)
    expect(lineHeight).toBeCloseTo(GREETING_LINE_HEIGHT)
  })

  test('줄 간격은 언제나 실제로 그린 크기를 따른다 ★ 이 화면의 버그였다', () => {
    // 폭에 막혀 33.5px로 줄어드는 줄을 50px로 요청한다. 고치기 전에는 줄 간격만
    // 요청한 50px 기준(59.8px)으로 벌어져서, 글자는 그대로인데 위아래만 떴다.
    const { size, lineHeight } = layoutGreeting(
      fakeCtx().ctx, ['오늘도 좋은 하루 보내세요'], 50, GREETING_FIT_WIDTH)
    expect(size).toBeLessThan(50)
    expect(lineHeight / size).toBeCloseTo(RATIO)
    expect(lineHeight).toBeLessThan(GREETING_LINE_HEIGHT * (50 / GREETING_SIZE_DEFAULT))
  })

  test('한 인사말 안에서 줄마다 크기가 달라지지 않는다', () => {
    // 줄마다 따로 맞추면 짧은 줄은 33px, 긴 줄은 24px로 나와 한 덩어리로 안 보인다.
    const lines = [...DEFAULT_LINES, '오늘도 좋은 하루 보내세요']
    const { size } = layoutGreeting(fakeCtx().ctx, lines, GREETING_SIZE_DEFAULT, 266)
    for (const line of lines) {
      expect(DESIGN_WIDTH(line, size)).toBeLessThanOrEqual(266)
    }
    // 가장 넓은 줄에 맞춘 값이라, 짧은 줄 혼자 원래 크기로 남지 않는다.
    expect(size).toBeLessThan(GREETING_SIZE_DEFAULT)
  })

  test('빈 줄은 크기를 끌어내리지 않는다', () => {
    const { size } = layoutGreeting(
      fakeCtx().ctx, ['미야 잉간 조아!', '', '심해서 미안해!'], GREETING_SIZE_DEFAULT, GREETING_FIT_WIDTH)
    expect(size).toBe(GREETING_SIZE_DEFAULT)
  })

  test('줄이 많거나 크기를 끝까지 올려도 영수증 인쇄물에 닿지 않는다', () => {
    // 슬라이더 최댓값(56)으로 네 줄을 요청한다. 폭만 보면 통과하는 짧은 줄이라,
    // 세로를 안 보면 마지막 줄이 캔버스 y=199의 인쇄물 위로 올라탄다.
    for (const count of [1, 2, 3, 4, 5]) {
      const lines = Array.from({ length: count }, () => '미야')
      const { size, lineHeight } = layoutGreeting(fakeCtx().ctx, lines, 56, GREETING_FIT_WIDTH)
      const inkBottom = (count - 1) * lineHeight + size * (29.5 / GREETING_SIZE_DEFAULT)
      expect(inkBottom).toBeLessThanOrEqual(GREETING_FIT_HEIGHT)
    }
  })

  test('기본 인사말 세 줄은 세로 한계에 걸리지 않는다', () => {
    // 세로 한계가 기본 동작을 건드리면 안 된다. 33px 세 줄은 바닥에서 한참 위다.
    const { size } = layoutGreeting(
      fakeCtx().ctx, DEFAULT_LINES, GREETING_SIZE_DEFAULT, GREETING_FIT_WIDTH)
    expect(size).toBe(GREETING_SIZE_DEFAULT)
  })

  test('기준 폭은 영수증 분홍 띠 안에 들어간다', () => {
    // 인사말이 놓인 줄(캔버스 y 56~175)에서 영수증은 x 80~488이 빈 분홍 띠다.
    // 가운데 정렬이라 가까운 쪽 모서리까지 거리의 두 배가 쓸 수 있는 폭이다.
    const centerX = positions.greeting.x + positions.greeting.w / 2
    const room = 2 * Math.min(centerX - 80, 488 - centerX)
    expect(GREETING_FIT_WIDTH).toBeLessThanOrEqual(room)
    // 기록된 상자 폭(266)은 샘플 문구의 잉크 폭일 뿐이라 이보다 좁다.
    expect(GREETING_FIT_WIDTH).toBeGreaterThan(positions.greeting.w)
  })
})
