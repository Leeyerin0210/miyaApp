# 주간 스케줄표 이미지 자동 생성 구현 계획

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 어드민에서 주를 고르면 그 주 `schedules`로 1920×1080 스케줄표 PNG를 만들어 내려받는다.

**Architecture:** PSD에서 고정 레이어를 PNG로 한 번 추출해 어드민에 정적 에셋으로 넣는다(`scripts/extract-schedule-assets.mjs`). 런타임에는 PSD를 읽지 않고, 브라우저 캔버스에 에셋을 순서대로 그린 뒤 텍스트만 얹는다. Firestore는 읽기만 하고 Storage에는 쓰지 않는다.

**Tech Stack:** ag-psd + pngjs (추출, Node), React + TypeScript + Vite (어드민), Canvas 2D (합성), vitest (테스트)

## Global Constraints

- 캔버스 크기는 **1920 × 1080** 고정.
- 카드 텍스트 폰트는 전부 **BMJUAOTF**(배민 주아). 원본에 섞여 있던 `TTGulimH`는 쓰지 않는다.
- 폰트는 **TTF/OTF 원본 그대로** 싣는다. woff2로 변환하지 않는다 — 어그로체 라이선스가 폰트 파일 수정을 금지한다.
- 어드민 코드는 **한국어 주석**, 기존 파일들과 같은 톤(무엇을 하는지가 아니라 왜 그런지를 적는다).
- Firestore에 **쓰지 않는다.** Storage에 **올리지 않는다.**
- 커밋 메시지는 저장소 관례를 따른다(`feat: ...한다` 형태의 한국어).

## 파일 구조

| 파일 | 책임 |
|---|---|
| `scripts/extract-schedule-assets.mjs` | PSD → PNG 17장 + `positions.json`. 디자인이 바뀔 때만 실행 |
| `admin/src/schedule-image/assets/` | 추출된 PNG·`positions.json`·폰트 3종 |
| `admin/src/schedule-image/fonts.css` | `@font-face` 선언 |
| `admin/src/schedule-image/loadFonts.ts` | 폰트 로딩 대기 + 누락 감지 |
| `admin/src/schedule-image/buildWeekModel.ts` | 일정 → 카드 모델. 순수 함수, 테스트 대상 |
| `admin/src/schedule-image/renderScheduleImage.ts` | 캔버스 합성 |
| `admin/src/schedule-image/ScheduleImagePage.tsx` | 화면 |
| `admin/src/App.tsx` | 탭 추가 |

---

### Task 1: PSD 추출 스크립트

PSD에서 고정 레이어를 PNG로 뽑고 좌표·스타일을 JSON으로 남긴다. 이 스크립트의 산출물이 이후 모든 태스크의 입력이다.

**Files:**
- Create: `scripts/extract-schedule-assets.mjs`
- Modify: `scripts/package.json`
- Output: `admin/src/schedule-image/assets/*.png`, `admin/src/schedule-image/assets/positions.json`

**Interfaces:**
- Produces: `positions.json` — 아래 스키마. Task 4가 읽는다.

```json
{
  "canvas": { "width": 1920, "height": 1080 },
  "cards": {
    "mon": { "x": 520, "y": 108, "w": 269, "h": 276,
             "title": { "x": 542, "y": 242, "w": 224, "size": 33.33, "color": "#2c2222" },
             "subtitle": { "x": 560, "y": 284, "w": 188, "size": 20.83, "color": "#ffadb3" },
             "time": { "x": 671, "y": 344, "w": 75, "size": 18.75, "color": "#87252c" } }
  },
  "receipt": { "x": 80, "y": -120, "w": 1026, "h": 1321 },
  "dateRange": { "x": 266, "y": 280, "w": 34, "size": 20.83, "color": "#2c2222" },
  "greeting": { "x": 153, "y": 56, "w": 266, "size": 23.33, "color": "#191919", "lineHeight": 41 },
  "pictureBy": { "x": 729, "y": 948, "w": 340, "size": 20.83, "color": "#252525" }
}
```

- [ ] **Step 1: 의존성 추가**

`scripts/package.json`의 `dependencies`에 추가하고 `npm install`:

```json
"ag-psd": "^28.0.0",
"pngjs": "^7.0.0"
```

- [ ] **Step 2: 추출 스크립트 작성**

Create `scripts/extract-schedule-assets.mjs`:

```js
// PSD → 스케줄표 정적 에셋.
//
// 런타임에 PSD를 읽지 않는 이유는 설계 문서에 적어 뒀다(36MB 파싱 비용, 레이어
// 효과 재현 불가). 대신 디자인이 바뀌면 이 스크립트를 다시 돌린다.
//
// 사용법: node extract-schedule-assets.mjs "C:/경로/미야 스케쥴표.psd"
import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { initializeCanvas, readPsd } from "ag-psd";
import { PNG } from "pngjs";

const __dirname = dirname(fileURLToPath(import.meta.url));
const OUT = join(__dirname, "..", "admin", "src", "schedule-image", "assets");

// ag-psd는 ImageData를 만들 때 canvas를 거친다. 픽셀 버퍼만 있으면 되므로
// createImageData만 구현한 껍데기를 준다 — 네이티브 node-canvas를 피한다.
initializeCanvas((width, height) => ({
  width, height,
  getContext: () => ({
    createImageData: (w, h) => ({ width: w, height: h, data: new Uint8ClampedArray(w * h * 4) }),
  }),
}));

const psdPath = process.argv[2];
if (!psdPath) {
  console.error('사용법: node extract-schedule-assets.mjs "<PSD 경로>"');
  process.exit(1);
}

const psd = readPsd(readFileSync(psdPath), {
  useImageData: true, skipCompositeImageData: true, skipThumbnail: true,
});

const DAYS = [
  ["월요일", "mon"], ["화요일", "tue"], ["수요일", "wed"], ["목요일", "thu"],
  ["금요일", "fri"], ["토요일", "sat"], ["일요일", "sun"],
];

const root = psd.children[0].children;            // "아트보드 1"
const bgGroup = root.find((c) => c.name === "배경");
const onlineGroup = root.find((c) => c.name === "온라인");
const offlineGroup = onlineGroup.children.find((c) => c.name === "오프라인");
const receiptGroup = root.find((c) => c.name === "영수증");

mkdirSync(OUT, { recursive: true });

function savePng(layer, file) {
  const w = layer.right - layer.left;
  const h = layer.bottom - layer.top;
  const png = new PNG({ width: w, height: h });
  png.data = Buffer.from(layer.imageData.data);
  writeFileSync(join(OUT, file), PNG.sync.write(png));
  return { x: layer.left, y: layer.top, w, h };
}

// 그레이디언트 칠 레이어는 픽셀이 없다(vectorFill에 정의만 있다). 직접 그린다.
// angle 0 = 좌→우. 아트가 multiply로 얹히므로 이 명암이 아트를 왼쪽으로
// 어둡게 녹이는 역할을 한다 — 빠뜨리면 합성이 전혀 달라 보인다.
function writeBase(gradLayer) {
  const { colorStops, scale, offset } = gradLayer.vectorFill;
  const [from, to] = colorStops;
  const png = new PNG({ width: 1920, height: 1080 });
  const span = 1920 * scale;
  const start = 1920 * (0.5 + offset.x) - span / 2;
  for (let x = 0; x < 1920; x += 1) {
    const t = Math.min(1, Math.max(0, (x - start) / span));
    const r = from.color.r + (to.color.r - from.color.r) * t;
    const g = from.color.g + (to.color.g - from.color.g) * t;
    const b = from.color.b + (to.color.b - from.color.b) * t;
    for (let y = 0; y < 1080; y += 1) {
      const i = (y * 1920 + x) * 4;
      png.data[i] = Math.round(r);
      png.data[i + 1] = Math.round(g);
      png.data[i + 2] = Math.round(b);
      png.data[i + 3] = 255;
    }
  }
  writeFileSync(join(OUT, "base.png"), PNG.sync.write(png));
}

// 텍스트 레이어는 이름이 곧 내용이라 이름으로 못 찾는다. 크기로 가른다.
function classifyBySize(textLayers) {
  const pick = (size) => textLayers.find((l) => Math.round(l.text.style.fontSize) === size);
  return { title: pick(33), subtitle: pick(21), time: pick(19) };
}

function textBox(layer) {
  const s = layer.text.style;
  const c = s.fillColor;
  const hex = `#${[c.r, c.g, c.b].map((v) => Math.round(v).toString(16).padStart(2, "0")).join("")}`;
  return {
    x: layer.left, y: layer.top, w: layer.right - layer.left,
    size: Number(s.fontSize.toFixed(2)), color: hex,
  };
}

const positions = { canvas: { width: 1920, height: 1080 }, cards: {} };

writeBase(bgGroup.children.find((c) => c.name === "그레이디언트 칠 1"));
// BG는 캔버스보다 1px 크고 (-1,-1)에서 시작한다. 좌표를 기록해 두지 않으면
// 합성할 때 1px씩 밀린다.
positions.overlay = savePng(bgGroup.children.find((c) => c.name === "BG"), "overlay.png");

for (const [ko, en] of DAYS) {
  const on = onlineGroup.children.find((c) => c.name === ko && !Array.isArray(c.children));
  const off = offlineGroup.children.find((c) => c.name === ko);
  const box = savePng(on, `card-${en}-on.png`);
  savePng(off, `card-${en}-off.png`);

  const textGroup = onlineGroup.children.find((c) => c.name === `${ko}_텍스트`);
  const { title, subtitle, time } = classifyBySize(textGroup.children.filter((l) => l.text));
  positions.cards[en] = {
    ...box,
    title: textBox(title), subtitle: textBox(subtitle), time: textBox(time),
  };
}

const receiptLayer = receiptGroup.children.find((c) => !c.text && c.name === "영수증");
positions.receipt = savePng(receiptLayer, "receipt.png");

const receiptTexts = receiptGroup.children.filter((l) => l.text);
positions.dateRange = textBox(receiptTexts.find((l) => l.name === "날짜칸"));

const greeting = receiptTexts.find((l) => l.text.style.font.name === "SBAggroL");
positions.greeting = { ...textBox(greeting), lineHeight: 41 };

const pictureBy = receiptTexts.find((l) => l.text.style.font.name.startsWith("BlackHanSans"));
positions.pictureBy = textBox(pictureBy);

writeFileSync(join(OUT, "positions.json"), `${JSON.stringify(positions, null, 2)}\n`);

console.log(`에셋 ${17}개와 positions.json을 ${OUT}에 썼다.`);
```

- [ ] **Step 3: 실행**

```bash
cd scripts && node extract-schedule-assets.mjs "C:/Users/user/Downloads/미야 스케쥴표.psd"
```

Expected: `에셋 17개와 positions.json을 ... 에 썼다.`

- [ ] **Step 4: 산출물 검증**

```bash
ls admin/src/schedule-image/assets/*.png | wc -l    # 17이어야 한다 (base, overlay, receipt, 카드 14)
cat admin/src/schedule-image/assets/positions.json | head -30
```

`positions.json`의 `cards.mon.x`가 520, `cards.mon.title.size`가 33.33 근처인지 확인한다. 다르면 레이어 탐색이 잘못 걸린 것이다.

`base.png`와 `overlay.png`를 이미지 뷰어로 열어 본다. `overlay.png`는 대부분 투명하고 테두리·블랙레터·아이콘만 보여야 한다. `base.png`는 왼쪽이 거의 검고 오른쪽으로 갈수록 밝아지는 가로 그러데이션이어야 한다.

- [ ] **Step 5: 커밋**

```bash
git add scripts/extract-schedule-assets.mjs scripts/package.json scripts/package-lock.json admin/src/schedule-image/assets
git commit -m "feat: PSD에서 스케줄표 에셋을 뽑는 스크립트를 넣는다"
```

---

### Task 2: 주간 모델 (순수 함수)

일정 목록을 카드 7장으로 바꾸는 로직. 캔버스 없이 전부 테스트한다.

**Files:**
- Create: `admin/src/schedule-image/buildWeekModel.ts`
- Test: `admin/src/schedule-image/buildWeekModel.test.ts`

**Interfaces:**
- Consumes: 없음
- Produces:
  - `type DayKey = 'mon'|'tue'|'wed'|'thu'|'fri'|'sat'|'sun'`
  - `interface ScheduleInput { date: string; startTime?: string | null; title: string; description?: string | null }`
  - `interface DayCard { day: DayKey; date: string; on: boolean; title: string; subtitle: string; time: string }`
  - `interface WeekModel { cards: DayCard[]; dateRange: string; duplicateDates: string[] }`
  - `function buildWeekModel(mondayIso: string, schedules: ScheduleInput[]): WeekModel`
  - `function formatTime(hhmm: string): string`
  - `function buildDateRange(mondayIso: string): string`

- [ ] **Step 1: 실패하는 테스트 작성**

Create `admin/src/schedule-image/buildWeekModel.test.ts`:

```ts
import { describe, expect, test } from 'vitest'
import { buildDateRange, buildWeekModel, formatTime } from './buildWeekModel'

describe('formatTime', () => {
  test('오후를 PM으로 적는다', () => {
    expect(formatTime('20:00')).toBe('PM 08:00')
  })
  test('오후 1시는 PM 01:00이다', () => {
    expect(formatTime('13:00')).toBe('PM 01:00')
  })
  test('정오는 PM 12:00이다', () => {
    expect(formatTime('12:00')).toBe('PM 12:00')
  })
  test('자정은 AM 12:00이다', () => {
    expect(formatTime('00:00')).toBe('AM 12:00')
  })
  test('오전은 AM으로 적는다', () => {
    expect(formatTime('09:30')).toBe('AM 09:30')
  })
})

describe('buildDateRange', () => {
  test('같은 달이면 일자만 적는다', () => {
    expect(buildDateRange('2026-08-03')).toBe('3~9')
  })
  test('달을 넘기면 월을 함께 적는다', () => {
    expect(buildDateRange('2026-07-27')).toBe('7/27~8/2')
  })
})

describe('buildWeekModel', () => {
  const schedules = [
    { date: '2026-08-03', startTime: '13:00', title: '미야미야 진짜일함', description: '진짜로오늘은일할꺼니까' },
    { date: '2026-08-06', startTime: '20:00', title: '너목장 해보기', description: null },
  ]

  test('일곱 장을 월요일부터 만든다', () => {
    const model = buildWeekModel('2026-08-03', schedules)
    expect(model.cards.map((c) => c.day)).toEqual(['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun'])
  })

  test('일정이 있는 날은 ON, 없는 날은 OFF다', () => {
    const model = buildWeekModel('2026-08-03', schedules)
    expect(model.cards.find((c) => c.day === 'mon')?.on).toBe(true)
    expect(model.cards.find((c) => c.day === 'thu')?.on).toBe(true)
    expect(model.cards.find((c) => c.day === 'tue')?.on).toBe(false)
  })

  test('제목과 부제와 시간을 채운다', () => {
    const mon = buildWeekModel('2026-08-03', schedules).cards[0]
    expect(mon.title).toBe('미야미야 진짜일함')
    expect(mon.subtitle).toBe('진짜로오늘은일할꺼니까')
    expect(mon.time).toBe('PM 01:00')
  })

  test('부제가 없으면 빈 문자열이다', () => {
    const thu = buildWeekModel('2026-08-03', schedules).cards[3]
    expect(thu.subtitle).toBe('')
  })

  test('시간 미정이면 시간 자리를 비운다', () => {
    const model = buildWeekModel('2026-08-03', [
      { date: '2026-08-03', startTime: null, title: '미정 방송' },
    ])
    expect(model.cards[0].time).toBe('')
  })

  test('한 날에 일정이 둘이면 이른 시각을 쓰고 그 날짜를 알린다', () => {
    const model = buildWeekModel('2026-08-03', [
      { date: '2026-08-03', startTime: '20:00', title: '늦은 것' },
      { date: '2026-08-03', startTime: '13:00', title: '이른 것' },
    ])
    expect(model.cards[0].title).toBe('이른 것')
    expect(model.duplicateDates).toEqual(['2026-08-03'])
  })

  test('그 주 밖의 일정은 무시한다', () => {
    const model = buildWeekModel('2026-08-03', [
      { date: '2026-08-10', startTime: '20:00', title: '다음 주' },
    ])
    expect(model.cards.every((c) => !c.on)).toBe(true)
  })
})
```

- [ ] **Step 2: 실패 확인**

Run: `cd admin && npx vitest run src/schedule-image/buildWeekModel.test.ts`
Expected: FAIL — `Failed to resolve import './buildWeekModel'`

- [ ] **Step 3: 구현**

Create `admin/src/schedule-image/buildWeekModel.ts`:

```ts
export type DayKey = 'mon' | 'tue' | 'wed' | 'thu' | 'fri' | 'sat' | 'sun'

const DAY_ORDER: DayKey[] = ['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun']

/** 화면과 경고 문구에서 쓰는 요일 이름. 두 곳이 갈리지 않게 여기 한 곳에 둔다. */
export const DAY_LABEL: Record<DayKey, string> = {
  mon: '월', tue: '화', wed: '수', thu: '목', fri: '금', sat: '토', sun: '일',
}

export interface ScheduleInput {
  date: string          // "2026-08-03"
  startTime?: string | null  // "20:00"
  title: string
  description?: string | null
}

export interface DayCard {
  day: DayKey
  date: string
  on: boolean
  title: string
  subtitle: string
  time: string
}

export interface WeekModel {
  cards: DayCard[]
  dateRange: string
  /** 일정이 둘 이상이라 첫 번째만 쓴 날. 화면에서 알려 준다. */
  duplicateDates: string[]
}

/** "2026-08-03" → Date (자정, 로컬). 시간대 때문에 하루씩 밀리지 않게 직접 만든다. */
function parseIso(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number)
  return new Date(y, m - 1, d)
}

function toIso(date: Date): string {
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${m}-${d}`
}

export function formatTime(hhmm: string): string {
  const [h, m] = hhmm.split(':').map(Number)
  const meridiem = h < 12 ? 'AM' : 'PM'
  // 0시와 12시는 12로 적는다. 나머지는 12로 나눈 나머지다.
  const hour12 = h % 12 === 0 ? 12 : h % 12
  return `${meridiem} ${String(hour12).padStart(2, '0')}:${String(m).padStart(2, '0')}`
}

export function buildDateRange(mondayIso: string): string {
  const start = parseIso(mondayIso)
  const end = new Date(start)
  end.setDate(end.getDate() + 6)
  // 같은 달이면 일자만 적는 것이 원본 디자인("1~7")이다.
  if (start.getMonth() === end.getMonth()) {
    return `${start.getDate()}~${end.getDate()}`
  }
  return `${start.getMonth() + 1}/${start.getDate()}~${end.getMonth() + 1}/${end.getDate()}`
}

export function buildWeekModel(mondayIso: string, schedules: ScheduleInput[]): WeekModel {
  const monday = parseIso(mondayIso)
  const duplicateDates: string[] = []

  const cards = DAY_ORDER.map((day, index) => {
    const date = new Date(monday)
    date.setDate(date.getDate() + index)
    const iso = toIso(date)

    const sameDay = schedules.filter((s) => s.date === iso)
    if (sameDay.length === 0) {
      return { day, date: iso, on: false, title: '', subtitle: '', time: '' }
    }
    if (sameDay.length > 1) duplicateDates.push(iso)

    // 카드는 하루 한 장뿐이라 하나를 골라야 한다. 그날의 대표 방송은 대개 첫 방송이다.
    // 시간이 없는 일정은 뒤로 민다.
    const chosen = [...sameDay].sort((a, b) =>
      (a.startTime ?? '99:99').localeCompare(b.startTime ?? '99:99'))[0]

    return {
      day,
      date: iso,
      on: true,
      title: chosen.title,
      subtitle: chosen.description ?? '',
      time: chosen.startTime ? formatTime(chosen.startTime) : '',
    }
  })

  return { cards, dateRange: buildDateRange(mondayIso), duplicateDates }
}
```

- [ ] **Step 4: 통과 확인**

Run: `cd admin && npx vitest run src/schedule-image/buildWeekModel.test.ts`
Expected: PASS (14 tests)

- [ ] **Step 5: 커밋**

```bash
git add admin/src/schedule-image/buildWeekModel.ts admin/src/schedule-image/buildWeekModel.test.ts
git commit -m "feat: 주간 일정을 스케줄표 카드 모델로 바꾼다"
```

---

### Task 3: 폰트 탑재와 로딩 검증

폰트가 없으면 캔버스가 조용히 기본 폰트로 대체한다. 그 결과물이 나가는 것이 최악이라, 그리기 전에 막는다.

**Files:**
- Create: `admin/src/schedule-image/assets/fonts/` (폰트 3개 복사)
- Create: `admin/src/schedule-image/fonts.css`
- Create: `admin/src/schedule-image/loadFonts.ts`
- Test: `admin/src/schedule-image/loadFonts.test.ts`

**Interfaces:**
- Produces:
  - `const SCHEDULE_FONTS: readonly string[]` — `['BMJUA', 'SBAggroL', 'BlackHanSans']`
  - `function missingFonts(check: (spec: string) => boolean): string[]`
  - `async function loadScheduleFonts(): Promise<string[]>` — 누락된 폰트 이름 배열(빈 배열이면 정상)

- [ ] **Step 1: 폰트 파일 복사**

```bash
mkdir -p admin/src/schedule-image/assets/fonts
cp "$LOCALAPPDATA/Microsoft/Windows/Fonts/BMJUA_otf.otf" admin/src/schedule-image/assets/fonts/
cp "$LOCALAPPDATA/Microsoft/Windows/Fonts/SB 어그로 L.ttf" admin/src/schedule-image/assets/fonts/SBAggroL.ttf
cp "$LOCALAPPDATA/Microsoft/Windows/Fonts/BlackHanSans-Regular.ttf" admin/src/schedule-image/assets/fonts/
```

파일명에 공백이 있으면 빌드 도구가 경로를 잘못 다루는 일이 있어 `SBAggroL.ttf`로 바꿔 넣는다.

- [ ] **Step 2: `@font-face` 선언**

Create `admin/src/schedule-image/fonts.css`:

```css
/*
 * 스케줄표 전용 폰트. 어그로체 라이선스가 폰트 파일의 수정·복제·배포를 금지하므로
 * woff2로 변환하지 않고 원본을 그대로 싣는다(임베딩은 명시적으로 허용된다).
 * 어드민 전용이라 용량을 아낄 이유가 없다.
 */
@font-face {
  font-family: 'BMJUA';
  src: url('./assets/fonts/BMJUA_otf.otf') format('opentype');
  font-display: block;
}
@font-face {
  font-family: 'SBAggroL';
  src: url('./assets/fonts/SBAggroL.ttf') format('truetype');
  font-display: block;
}
@font-face {
  font-family: 'BlackHanSans';
  src: url('./assets/fonts/BlackHanSans-Regular.ttf') format('truetype');
  font-display: block;
}
```

- [ ] **Step 3: 실패하는 테스트 작성**

Create `admin/src/schedule-image/loadFonts.test.ts`:

```ts
import { describe, expect, test } from 'vitest'
import { SCHEDULE_FONTS, missingFonts } from './loadFonts'

describe('missingFonts', () => {
  test('전부 있으면 빈 배열이다', () => {
    expect(missingFonts(() => true)).toEqual([])
  })

  test('없는 폰트를 이름으로 돌려준다', () => {
    const check = (spec: string) => !spec.includes('SBAggroL')
    expect(missingFonts(check)).toEqual(['SBAggroL'])
  })

  test('전부 없으면 셋 다 돌려준다', () => {
    expect(missingFonts(() => false)).toEqual([...SCHEDULE_FONTS])
  })

  test('16px 규격으로 물어본다', () => {
    const asked: string[] = []
    missingFonts((spec) => { asked.push(spec); return true })
    expect(asked).toEqual(['16px BMJUA', '16px SBAggroL', '16px BlackHanSans'])
  })
})
```

- [ ] **Step 4: 실패 확인**

Run: `cd admin && npx vitest run src/schedule-image/loadFonts.test.ts`
Expected: FAIL — `Failed to resolve import './loadFonts'`

- [ ] **Step 5: 구현**

Create `admin/src/schedule-image/loadFonts.ts`:

```ts
import './fonts.css'

/** 캔버스가 쓰는 폰트. 하나라도 없으면 결과물이 조용히 망가진다. */
export const SCHEDULE_FONTS = ['BMJUA', 'SBAggroL', 'BlackHanSans'] as const

/**
 * 없는 폰트의 이름을 돌려준다.
 *
 * `check`를 주입받는 이유는 테스트 때문이다. jsdom에는 document.fonts가 없다.
 */
export function missingFonts(check: (spec: string) => boolean): string[] {
  return SCHEDULE_FONTS.filter((name) => !check(`16px ${name}`))
}

/**
 * 폰트를 모두 불러오고, 그래도 없는 것이 있으면 이름을 돌려준다.
 *
 * 캔버스는 없는 폰트를 요구하면 예외를 던지지 않고 기본 폰트로 그린다. 그래서
 * 호출한 쪽이 이 결과를 보고 다운로드를 막아야 한다.
 */
export async function loadScheduleFonts(): Promise<string[]> {
  await Promise.all(SCHEDULE_FONTS.map((name) =>
    document.fonts.load(`16px ${name}`).catch(() => undefined)))
  return missingFonts((spec) => document.fonts.check(spec))
}
```

- [ ] **Step 6: 통과 확인**

Run: `cd admin && npx vitest run src/schedule-image/loadFonts.test.ts`
Expected: PASS (4 tests)

- [ ] **Step 7: 커밋**

```bash
git add admin/src/schedule-image/assets/fonts admin/src/schedule-image/fonts.css admin/src/schedule-image/loadFonts.ts admin/src/schedule-image/loadFonts.test.ts
git commit -m "feat: 스케줄표 폰트를 싣고 누락을 감지한다"
```

---

### Task 4: 캔버스 합성

**Files:**
- Create: `admin/src/schedule-image/renderScheduleImage.ts`
- Test: `admin/src/schedule-image/renderScheduleImage.test.ts`

**Interfaces:**
- Consumes: `WeekModel`, `DayCard`, `DayKey` (Task 2), `positions.json` (Task 1)
- Produces:
  - `interface ArtPlacement { x: number; y: number; scale: number }`
  - `interface RenderInput { model: WeekModel; greeting: string; dateRange: string; pictureBy: string; art: HTMLImageElement | null; artPlacement: ArtPlacement }`
  - `interface RenderResult { canvas: HTMLCanvasElement; shrunk: string[] }`
  - `function fitFontSize(ctx: CanvasRenderingContext2D, text: string, family: string, baseSize: number, maxWidth: number): number`
  - `async function renderScheduleImage(input: RenderInput): Promise<RenderResult>`

`shrunk`는 칸을 넘겨 글자를 줄인 항목의 이름이다(예: `월 제목`). 화면이 이걸 그대로 보여 준다 — 설계 문서의 "소리 없이 잘리지 않게 한다"가 이 값에 걸려 있다.

- [ ] **Step 1: 실패하는 테스트 작성**

크기 축소 로직만 테스트한다. 캔버스 합성 자체는 좌표를 PSD에서 뽑아 쓰므로 손으로 틀릴 여지가 없고, 눈으로 보는 편이 빠르다.

Create `admin/src/schedule-image/renderScheduleImage.test.ts`:

```ts
import { describe, expect, test } from 'vitest'
import { fitFontSize } from './renderScheduleImage'

/** 글자 하나당 폭이 글자 크기의 절반이라고 보는 가짜 컨텍스트. */
function fakeCtx(): CanvasRenderingContext2D {
  let size = 0
  return {
    set font(value: string) { size = Number.parseFloat(value) },
    get font() { return `${size}px x` },
    measureText: (text: string) => ({ width: text.length * size * 0.5 }),
  } as unknown as CanvasRenderingContext2D
}

describe('fitFontSize', () => {
  test('넉넉하면 원래 크기를 쓴다', () => {
    expect(fitFontSize(fakeCtx(), '짧음', 'BMJUA', 33, 200)).toBe(33)
  })

  test('넘치면 줄인다', () => {
    const size = fitFontSize(fakeCtx(), '아주아주아주아주긴제목입니다', 'BMJUA', 33, 100)
    expect(size).toBeLessThan(33)
    expect(size * 14 * 0.5).toBeLessThanOrEqual(100)
  })

  test('빈 문자열은 원래 크기다', () => {
    expect(fitFontSize(fakeCtx(), '', 'BMJUA', 33, 100)).toBe(33)
  })

  test('아무리 길어도 원래 크기의 절반 밑으로는 안 줄인다', () => {
    const size = fitFontSize(fakeCtx(), '가'.repeat(200), 'BMJUA', 33, 50)
    expect(size).toBeGreaterThanOrEqual(16.5)
  })
})
```

- [ ] **Step 2: 실패 확인**

Run: `cd admin && npx vitest run src/schedule-image/renderScheduleImage.test.ts`
Expected: FAIL — `Failed to resolve import './renderScheduleImage'`

- [ ] **Step 3: 구현**

Create `admin/src/schedule-image/renderScheduleImage.ts`:

```ts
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
  if (art) {
    ctx.globalCompositeOperation = 'multiply'
    ctx.drawImage(art, artPlacement.x, artPlacement.y,
      art.width * artPlacement.scale, art.height * artPlacement.scale)
    ctx.globalCompositeOperation = 'source-over'
  }

  ctx.drawImage(overlayImg, positions.overlay.x, positions.overlay.y)

  const shrunk: string[] = []

  for (const card of model.cards) {
    const box = positions.cards[card.day]
    const img = await loadImage(card.on ? CARD_SRC[card.day].on : CARD_SRC[card.day].off)
    ctx.drawImage(img, box.x, box.y)
    if (!card.on) continue
    if (drawFitted(ctx, card.title, box.title, 'BMJUA')) shrunk.push(`${DAY_LABEL[card.day]} 제목`)
    if (drawFitted(ctx, card.subtitle, box.subtitle, 'BMJUA')) shrunk.push(`${DAY_LABEL[card.day]} 부제`)
    drawFitted(ctx, card.time, box.time, 'BMJUA')
  }

  ctx.drawImage(receiptImg, positions.receipt.x, positions.receipt.y)

  drawFitted(ctx, dateRange, positions.dateRange, 'BMJUA')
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
```

- [ ] **Step 4: 통과 확인**

Run: `cd admin && npx vitest run src/schedule-image/renderScheduleImage.test.ts`
Expected: PASS (4 tests)

- [ ] **Step 5: 커밋**

```bash
git add admin/src/schedule-image/renderScheduleImage.ts admin/src/schedule-image/renderScheduleImage.test.ts
git commit -m "feat: 스케줄표를 캔버스에 합성한다"
```

---

### Task 5: 생성 화면

**Files:**
- Create: `admin/src/schedule-image/ScheduleImagePage.tsx`
- Modify: `admin/src/App.tsx:9-10,37-38`
- Modify: `admin/src/components/NavBar.tsx:7-11,33-38`

**Interfaces:**
- Consumes: `buildWeekModel`, `ScheduleInput` (Task 2), `loadScheduleFonts` (Task 3), `renderScheduleImage`, `RenderResult`, `ArtPlacement` (Task 4)
- Produces: `function ScheduleImagePage(): JSX.Element`

- [ ] **Step 1: 화면 작성**

Create `admin/src/schedule-image/ScheduleImagePage.tsx`:

```tsx
import { useEffect, useMemo, useRef, useState } from 'react'
import { collection, onSnapshot, orderBy, query } from 'firebase/firestore'
import { db } from '../firebase'
import { DAY_LABEL, buildWeekModel, type ScheduleInput } from './buildWeekModel'
import { loadScheduleFonts } from './loadFonts'
import { renderScheduleImage, type ArtPlacement } from './renderScheduleImage'

/** 그 주의 월요일을 구한다. 일요일이면 엿새 전이 월요일이다. */
function mondayOf(iso: string): string {
  const [y, m, d] = iso.split('-').map(Number)
  const date = new Date(y, m - 1, d)
  const offset = (date.getDay() + 6) % 7
  date.setDate(date.getDate() - offset)
  const mm = String(date.getMonth() + 1).padStart(2, '0')
  const dd = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${mm}-${dd}`
}

export function ScheduleImagePage() {
  const [monday, setMonday] = useState(() => mondayOf(new Date().toISOString().slice(0, 10)))
  const [schedules, setSchedules] = useState<ScheduleInput[]>([])
  const [greeting, setGreeting] = useState('미야 잉간 조아!\n요즘 멘헤라가 너무\n심해서 미안해!')
  const [pictureBy, setPictureBy] = useState('PICTURE BY :                       MIYA')
  const [art, setArt] = useState<HTMLImageElement | null>(null)
  const [placement, setPlacement] = useState<ArtPlacement>({ x: 399, y: 0, scale: 1 })
  const [missing, setMissing] = useState<string[]>([])
  const [shrunk, setShrunk] = useState<string[]>([])
  const [busy, setBusy] = useState(false)
  const previewRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    const q = query(collection(db, 'schedules'), orderBy('date'))
    return onSnapshot(q, (snap) => {
      setSchedules(snap.docs.map((d) => d.data() as ScheduleInput))
    })
  }, [])

  useEffect(() => { loadScheduleFonts().then(setMissing) }, [])

  const model = useMemo(() => buildWeekModel(monday, schedules), [monday, schedules])
  // 카드 텍스트는 화면에서 고칠 수 있다. 다만 이미지에만 반영하고 Firestore에는
  // 쓰지 않는다 — 카드 폭에 맞춰 문구를 줄이는 일 때문에 실제 일정이 바뀌면
  // 앱에 잘못된 내용이 나간다.
  const [edits, setEdits] = useState<Record<string, Partial<{ title: string; subtitle: string; time: string }>>>({})
  useEffect(() => { setEdits({}) }, [monday])

  const editedModel = useMemo(() => ({
    ...model,
    cards: model.cards.map((c) => ({ ...c, ...edits[c.day] })),
  }), [model, edits])

  const [dateRange, setDateRange] = useState(model.dateRange)
  useEffect(() => { setDateRange(model.dateRange) }, [model.dateRange])

  async function draw() {
    const { canvas, shrunk: tooLong } = await renderScheduleImage({
      model: editedModel, greeting, dateRange, pictureBy, art, artPlacement: placement,
    })
    // 내용이 같으면 이전 배열을 그대로 둔다. 매번 새 배열을 넣으면 상태가
    // 바뀐 것으로 보여 다시 그리고, 그리면 또 상태가 바뀌어 무한히 돈다.
    setShrunk((prev) => (prev.join('|') === tooLong.join('|') ? prev : tooLong))
    const host = previewRef.current
    if (!host) return
    host.replaceChildren(canvas)
    canvas.style.width = '100%'
    canvas.style.height = 'auto'
  }

  // 의존성을 명시한다. 배열을 빼면 렌더마다 다시 그리게 되고, 그리기가 상태를
  // 건드리므로 멈추지 않는다.
  useEffect(() => {
    void draw()
  }, [editedModel, greeting, dateRange, pictureBy, art, placement])

  async function download() {
    setBusy(true)
    try {
      const { canvas } = await renderScheduleImage({
        model: editedModel, greeting, dateRange, pictureBy, art, artPlacement: placement,
      })
      const blob = await new Promise<Blob | null>((r) => canvas.toBlob(r, 'image/png'))
      if (!blob) return
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = `미야_스케줄표_${monday}.png`
      a.click()
      URL.revokeObjectURL(url)
    } finally {
      setBusy(false)
    }
  }

  function pickArt(file: File | undefined) {
    if (!file) return
    const img = new Image()
    img.onload = () => setArt(img)
    img.src = URL.createObjectURL(file)
  }

  return (
    <div className="page">
      <p className="panel-title">스케줄표 이미지</p>

      {missing.length > 0 && (
        <p className="error-text">
          폰트를 불러오지 못했습니다: {missing.join(', ')}. 이대로 만들면 글꼴이 달라집니다.
        </p>
      )}
      {model.duplicateDates.length > 0 && (
        <p className="hint-text">
          {model.duplicateDates.join(', ')}에 일정이 둘 이상이라 이른 시각만 썼습니다.
        </p>
      )}
      {model.cards.every((c) => !c.on) && (
        <p className="hint-text">
          이 주에는 일정이 없습니다. 일곱 칸이 모두 OFF로 나갑니다.
        </p>
      )}
      {shrunk.length > 0 && (
        <p className="hint-text">
          칸을 넘겨 글자를 줄였습니다: {shrunk.join(', ')}. 문구를 짧게 고치는 편이 낫습니다.
        </p>
      )}

      <label>
        주 시작(월요일)
        <input type="date" value={monday} onChange={(e) => setMonday(mondayOf(e.target.value))} />
      </label>

      <label>
        날짜 범위
        <input value={dateRange} onChange={(e) => setDateRange(e.target.value)} />
      </label>

      <label>
        인사말 (줄바꿈 그대로 들어갑니다)
        <textarea rows={3} value={greeting} onChange={(e) => setGreeting(e.target.value)} />
      </label>

      <label>
        PICTURE BY
        <input value={pictureBy} onChange={(e) => setPictureBy(e.target.value)} />
      </label>

      <label>
        일러스트
        <input type="file" accept="image/*" onChange={(e) => pickArt(e.target.files?.[0])} />
      </label>

      <label>
        일러스트 크기 {placement.scale.toFixed(2)}배
        <input
          type="range" min="0.2" max="3" step="0.01" value={placement.scale}
          onChange={(e) => setPlacement((p) => ({ ...p, scale: Number(e.target.value) }))}
        />
      </label>
      <div className="row">
        <label>
          가로 위치
          <input type="number" value={placement.x}
            onChange={(e) => setPlacement((p) => ({ ...p, x: Number(e.target.value) }))} />
        </label>
        <label>
          세로 위치
          <input type="number" value={placement.y}
            onChange={(e) => setPlacement((p) => ({ ...p, y: Number(e.target.value) }))} />
        </label>
      </div>

      <p className="hint-text">아래 수정은 이미지에만 반영됩니다. 일정 데이터는 바뀌지 않습니다.</p>
      <table>
        <tbody>
          {editedModel.cards.map((card) => (
            <tr key={card.day}>
              <td>{DAY_LABEL[card.day]}</td>
              <td>{card.on ? 'ON' : 'OFF'}</td>
              <td>
                <input
                  value={card.title} disabled={!card.on}
                  onChange={(e) => setEdits((s) => ({ ...s, [card.day]: { ...s[card.day], title: e.target.value } }))}
                />
              </td>
              <td>
                <input
                  value={card.subtitle} disabled={!card.on}
                  onChange={(e) => setEdits((s) => ({ ...s, [card.day]: { ...s[card.day], subtitle: e.target.value } }))}
                />
              </td>
              <td>
                <input
                  value={card.time} disabled={!card.on}
                  onChange={(e) => setEdits((s) => ({ ...s, [card.day]: { ...s[card.day], time: e.target.value } }))}
                />
              </td>
            </tr>
          ))}
        </tbody>
      </table>

      <button className="btn" onClick={download} disabled={busy || missing.length > 0}>
        {busy ? '만드는 중' : 'PNG 내려받기'}
      </button>

      <div ref={previewRef} className="schedule-preview" />
    </div>
  )
}
```

- [ ] **Step 2: 라우트 등록**

`admin/src/App.tsx`의 import에 한 줄, `Routes` 안에 한 줄을 더한다:

```tsx
import { ScheduleImagePage } from './schedule-image/ScheduleImagePage'
```

```tsx
            <Route path="/schedules" element={<SchedulesPage />} />
            <Route path="/schedule-image" element={<ScheduleImagePage />} />
            <Route path="/ddays" element={<DDaysPage />} />
```

- [ ] **Step 3: 사이드바 항목 추가**

`admin/src/components/NavBar.tsx`의 `NAV`는 항목마다 `collection`을 요구한다(개수를 세어 보여 준다). 스케줄표 이미지는 자기 컬렉션이 없으므로 `collection`을 선택 항목으로 바꾼다.

```tsx
const NAV = [
  { to: '/themes', label: '테마 · 목소리', collection: 'themes' },
  { to: '/schedules', label: '방송 스케줄', collection: 'schedules' },
  // 이 화면은 자기 컬렉션이 없다. 스케줄을 읽어 이미지를 만들 뿐이라 셀 것이 없다.
  { to: '/schedule-image', label: '스케줄표 이미지' },
  { to: '/ddays', label: 'D-Day', collection: 'ddays' },
] as const satisfies readonly { to: string; label: string; collection?: string }[]
```

구독과 렌더링에서 `collection`이 없는 항목을 건너뛴다:

```tsx
  useEffect(() => {
    const unsubs = NAV.flatMap((item) =>
      'collection' in item
        ? [onSnapshot(collection(db, item.collection), (snap) => {
            setCounts((prev) => ({ ...prev, [item.collection]: snap.size }))
          })]
        : [],
    )
    return () => unsubs.forEach((u) => u())
  }, [])
```

```tsx
          <NavLink key={item.to} to={item.to}>
            {item.label}
            {'collection' in item && (
              <span className="nav-count">{counts[item.collection] ?? '·'}</span>
            )}
          </NavLink>
```

- [ ] **Step 4: 빌드와 lint**

```bash
cd admin && npm run lint && npm run build
```

Expected: 오류 없음. `tsc -b`가 타입까지 검사한다.

- [ ] **Step 5: 눈으로 확인**

```bash
cd admin && npm run dev
```

브라우저에서 새 탭을 연다. 확인할 것:

1. 일정이 있는 주를 고르면 해당 요일이 ON, 나머지가 OFF로 나온다
2. 미리보기가 원본 PNG(`미야 스케쥴표.png`)와 같은 배치로 보인다
3. 일러스트를 고르고 크기·위치를 바꾸면 미리보기가 따라 움직인다
4. `PNG 내려받기`가 1920×1080 파일을 떨군다
5. 카드 텍스트를 고쳐도 `일정 관리` 탭의 값이 그대로다

- [ ] **Step 6: 커밋**

```bash
git add admin/src/schedule-image/ScheduleImagePage.tsx admin/src/App.tsx
git commit -m "feat: 어드민에서 주간 스케줄표 이미지를 만든다"
```

---

### Task 6: 문서 갱신

**Files:**
- Modify: `docs/APP-OVERVIEW.md`
- Modify: `scripts/README.md`

- [ ] **Step 1: 어드민 기능 기록**

`docs/APP-OVERVIEW.md`의 관리자 웹 설명에 `스케줄표 이미지` 탭을 더한다. PSD에서 에셋을 뽑아 쓰며 디자인이 바뀌면 `scripts/extract-schedule-assets.mjs`를 다시 돌려야 한다는 사실을 함께 적는다. 이걸 적어 두지 않으면 다음 사람이 PNG를 손으로 고치려 든다.

- [ ] **Step 2: 스크립트 사용법 기록**

`scripts/README.md`에 `extract-schedule-assets.mjs` 절을 더한다. 언제 돌리는지(디자인 변경 시), PSD 경로를 인자로 받는다는 것, 산출물이 `admin/src/schedule-image/assets/`에 떨어진다는 것을 적는다.

- [ ] **Step 3: 전체 검증**

```bash
cd admin && npm run lint && npm run build && npx vitest run
```

Expected: 테스트 전부 통과(기존 `imageResize.test.ts` 포함), 빌드 성공

- [ ] **Step 4: 커밋**

```bash
git add docs/APP-OVERVIEW.md scripts/README.md
git commit -m "docs: 스케줄표 이미지 생성 절차를 적는다"
```
