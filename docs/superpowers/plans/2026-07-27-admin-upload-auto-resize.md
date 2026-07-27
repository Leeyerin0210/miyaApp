# 관리자 웹 업로드 자동 리사이즈 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 관리자 웹에서 이미지를 올릴 때 자동으로 크기를 줄여, 16MB짜리 원본이 Storage에 올라가는 일을 없앤다.

**Architecture:** 리사이즈 판정과 변환을 `admin/src/imageResize.ts` 한 모듈에 모으고, `ImageUploader`는 결과만 받아 쓴다. 정지 이미지는 브라우저 기본 API(`createImageBitmap` + `OffscreenCanvas`)로 처리해 번들 비용이 없고, 애니메이션 파일을 고른 순간에만 `wasm-vips`를 동적 `import()` 한다.

**Tech Stack:** TypeScript, React 19, Vite, vitest(신규), wasm-vips(신규, 지연 로딩)

## Global Constraints

- 긴 변 최대 **1600px**. 확대는 하지 않는다.
- WebP 품질: 정지 **0.82**, 움짤 **75**.
- `image/`로 시작하지 않는 MIME과 `image/svg+xml`은 **손대지 않는다**. `ImageUploader`는 목소리 오디오 업로드에도 재사용된다(`ThemeEditPage.tsx:354`).
- 리사이즈 실패는 **업로드를 막지 않는다**. 원본으로 진행하고 알리기만 한다.
- 결과가 WebP면 파일명 확장자도 `.webp`로 바꾼다. `ImageUploader.tsx:31`이 `file.name`에서 확장자를 뽑아 Storage 경로를 만든다.
- 새 파일은 기존 관리자 웹 스타일을 따른다: 주석은 한국어, 왜 그렇게 했는지를 적는다.

---

### Task 1: vitest 도입

**Files:**
- Modify: `admin/package.json`
- Create: `admin/src/sanity.test.ts` (이 태스크 끝에서 삭제)

**Interfaces:**
- Consumes: 없음
- Produces: `npm --prefix admin run test` 명령. 이후 모든 태스크가 이걸 쓴다.

- [ ] **Step 1: vitest 설치**

```bash
npm --prefix admin install -D vitest
```

- [ ] **Step 2: package.json에 test 스크립트 추가**

`admin/package.json`의 `scripts`에 한 줄 넣는다.

```json
"test": "vitest run"
```

기존 `dev`, `build`, `lint`, `preview`는 그대로 둔다.

- [ ] **Step 3: 러너가 실제로 도는지 확인할 임시 테스트**

`admin/src/sanity.test.ts`:

```ts
import { expect, test } from 'vitest'

test('vitest가 동작한다', () => {
  expect(1 + 1).toBe(2)
})
```

- [ ] **Step 4: 테스트 실행**

Run: `npm --prefix admin run test`
Expected: PASS, 1 passed

- [ ] **Step 5: 임시 테스트 삭제**

```bash
rm admin/src/sanity.test.ts
```

- [ ] **Step 6: 커밋**

```bash
git add admin/package.json admin/package-lock.json
git commit -m "test: 관리자 웹에 vitest를 도입한다"
```

---

### Task 2: 리사이즈 판정 순수 함수

**Files:**
- Create: `admin/src/imageResize.ts`
- Test: `admin/src/imageResize.test.ts`

**Interfaces:**
- Consumes: 없음
- Produces:
  - `MAX_EDGE: number` (1600)
  - `STILL_QUALITY: number` (0.82)
  - `ANIMATED_QUALITY: number` (75)
  - `shouldSkipResize(type: string): boolean`
  - `hasAnimationChunk(bytes: Uint8Array, type: string): boolean`
  - `targetSize(width: number, height: number, max?: number): { width: number; height: number }`
  - `withWebpExtension(name: string): string`

- [ ] **Step 1: 실패하는 테스트 작성**

`admin/src/imageResize.test.ts`:

```ts
import { describe, expect, test } from 'vitest'
import {
  hasAnimationChunk,
  shouldSkipResize,
  targetSize,
  withWebpExtension,
} from './imageResize'

describe('shouldSkipResize', () => {
  test('이미지가 아니면 건드리지 않는다', () => {
    expect(shouldSkipResize('audio/mpeg')).toBe(true)
    expect(shouldSkipResize('video/mp4')).toBe(true)
    expect(shouldSkipResize('application/octet-stream')).toBe(true)
    expect(shouldSkipResize('')).toBe(true)
  })

  test('SVG는 래스터화하면 손실이라 건드리지 않는다', () => {
    expect(shouldSkipResize('image/svg+xml')).toBe(true)
  })

  test('일반 이미지는 대상이다', () => {
    expect(shouldSkipResize('image/jpeg')).toBe(false)
    expect(shouldSkipResize('image/png')).toBe(false)
    expect(shouldSkipResize('image/webp')).toBe(false)
    expect(shouldSkipResize('image/gif')).toBe(false)
  })
})

describe('hasAnimationChunk', () => {
  test('GIF는 프레임을 세지 않고 애니메이션으로 본다', () => {
    expect(hasAnimationChunk(new Uint8Array([0x47, 0x49, 0x46]), 'image/gif')).toBe(true)
  })

  test('ANMF 청크가 있는 WebP는 애니메이션이다', () => {
    // RIFF....WEBPVP8X............ANMF
    const bytes = new Uint8Array(64)
    bytes.set([0x41, 0x4e, 0x4d, 0x46], 30) // "ANMF"
    expect(hasAnimationChunk(bytes, 'image/webp')).toBe(true)
  })

  test('ANMF가 없는 WebP는 정지 이미지다', () => {
    const bytes = new Uint8Array(64)
    bytes.set([0x56, 0x50, 0x38, 0x20], 12) // "VP8 "
    expect(hasAnimationChunk(bytes, 'image/webp')).toBe(false)
  })

  test('WebP도 GIF도 아니면 애니메이션이 아니다', () => {
    const bytes = new Uint8Array(64)
    bytes.set([0x41, 0x4e, 0x4d, 0x46], 30)
    expect(hasAnimationChunk(bytes, 'image/png')).toBe(false)
  })
})

describe('targetSize', () => {
  test('긴 변을 한도에 맞추고 비율을 유지한다', () => {
    expect(targetSize(8000, 4500, 1600)).toEqual({ width: 1600, height: 900 })
    expect(targetSize(4500, 8000, 1600)).toEqual({ width: 900, height: 1600 })
  })

  test('한도 이하는 그대로 둔다. 확대하지 않는다', () => {
    expect(targetSize(800, 450, 1600)).toEqual({ width: 800, height: 450 })
    expect(targetSize(1600, 900, 1600)).toEqual({ width: 1600, height: 900 })
  })

  test('정사각형도 처리한다', () => {
    expect(targetSize(3000, 3000, 1600)).toEqual({ width: 1600, height: 1600 })
  })
})

describe('withWebpExtension', () => {
  test('확장자를 webp로 바꾼다', () => {
    expect(withWebpExtension('main.jpeg')).toBe('main.webp')
    expect(withWebpExtension('a.b.png')).toBe('a.b.webp')
  })

  test('확장자가 없으면 붙인다', () => {
    expect(withWebpExtension('main')).toBe('main.webp')
  })

  test('점으로 시작하는 이름은 확장자로 보지 않는다', () => {
    expect(withWebpExtension('.hidden')).toBe('.hidden.webp')
  })
})
```

- [ ] **Step 2: 테스트 실행해서 실패 확인**

Run: `npm --prefix admin run test`
Expected: FAIL — `Failed to resolve import "./imageResize"`

- [ ] **Step 3: 최소 구현**

`admin/src/imageResize.ts`:

```ts
/** 긴 변의 최대 픽셀. 어떤 폰 화면보다 넓어서 육안 차이가 없다. */
export const MAX_EDGE = 1600
/** 정지 이미지 WebP 품질. 0~1. */
export const STILL_QUALITY = 0.82
/** 움짤 WebP 품질. libvips는 0~100을 쓴다. */
export const ANIMATED_QUALITY = 75

/**
 * 손대면 안 되는 파일인지 본다.
 *
 * ImageUploader는 목소리 오디오 업로드에도 재사용되므로, 이미지가 아닌 파일이
 * 반드시 그대로 통과해야 한다. SVG는 벡터라 래스터화하면 되돌릴 수 없다.
 */
export function shouldSkipResize(type: string): boolean {
  if (!type.startsWith('image/')) return true
  if (type === 'image/svg+xml') return true
  return false
}

/**
 * 애니메이션 파일인지 본다.
 *
 * GIF는 프레임 수를 세지 않고 전부 애니메이션으로 취급한다. 정지 GIF가 그
 * 경로로 가도 결과는 옳고, 프레임을 세려면 어차피 디코더가 필요하다.
 * WebP는 확장 포맷의 ANMF 청크 유무로 판정한다. 첫 ANMF는 헤더 직후에 오므로
 * 앞부분만 훑으면 된다.
 */
export function hasAnimationChunk(bytes: Uint8Array, type: string): boolean {
  if (type === 'image/gif') return true
  if (type !== 'image/webp') return false
  const limit = Math.min(bytes.length, 4096)
  for (let i = 0; i + 3 < limit; i += 1) {
    if (bytes[i] === 0x41 && bytes[i + 1] === 0x4e && bytes[i + 2] === 0x4d && bytes[i + 3] === 0x46) {
      return true
    }
  }
  return false
}

/** 긴 변만 한도에 맞춘다. 비율은 유지하고 확대는 하지 않는다. */
export function targetSize(
  width: number,
  height: number,
  max: number = MAX_EDGE,
): { width: number; height: number } {
  const longest = Math.max(width, height)
  if (longest <= max) return { width, height }
  const scale = max / longest
  return { width: Math.round(width * scale), height: Math.round(height * scale) }
}

/**
 * 파일명 확장자를 webp로 바꾼다.
 *
 * ImageUploader가 file.name에서 확장자를 뽑아 Storage 경로를 만들기 때문에,
 * 이걸 맞추지 않으면 WebP 데이터가 main.jpeg로 올라간다.
 */
export function withWebpExtension(name: string): string {
  const dot = name.lastIndexOf('.')
  if (dot <= 0) return `${name}.webp`
  return `${name.slice(0, dot)}.webp`
}
```

- [ ] **Step 4: 테스트 실행해서 통과 확인**

Run: `npm --prefix admin run test`
Expected: PASS, 13 passed

- [ ] **Step 5: 커밋**

```bash
git add admin/src/imageResize.ts admin/src/imageResize.test.ts
git commit -m "feat: 업로드 리사이즈 판정 규칙을 순수 함수로 만든다"
```

---

### Task 3: 정지 이미지 변환과 오케스트레이터

**Files:**
- Modify: `admin/src/imageResize.ts`
- Test: `admin/src/imageResize.test.ts`

**Interfaces:**
- Consumes: Task 2의 `shouldSkipResize`, `hasAnimationChunk`, `targetSize`, `withWebpExtension`, `MAX_EDGE`, `STILL_QUALITY`
- Produces:
  - `interface ResizeResult { file: File; originalBytes: number; resultBytes: number; changed: boolean; note: string | null }`
  - `resizeForUpload(file: File): Promise<ResizeResult>`
  - `formatBytes(n: number): string`
  - `describeResize(r: ResizeResult): string | null`

이 태스크에서 애니메이션 경로는 **원본 통과**로 둔다. Task 4가 그 자리를 채운다. 그래야 정지 이미지 경로를 먼저 끝까지 검증할 수 있다.

- [ ] **Step 1: 실패하는 테스트 작성**

`admin/src/imageResize.test.ts` 끝에 덧붙인다.

```ts
import { describeResize, formatBytes, resizeForUpload } from './imageResize'

describe('formatBytes', () => {
  test('사람이 읽는 크기로 바꾼다', () => {
    expect(formatBytes(1024)).toBe('1.0KB')
    expect(formatBytes(17_180_000)).toBe('16.4MB')
    expect(formatBytes(119_684)).toBe('116.9KB')
  })
})

describe('describeResize', () => {
  test('줄었으면 앞뒤 크기를 알린다', () => {
    const line = describeResize({
      file: new File([], 'main.webp'),
      originalBytes: 17_180_000,
      resultBytes: 119_684,
      changed: true,
      note: '8000×4500 → 1600×900',
    })
    expect(line).toBe('16.4MB → 116.9KB (8000×4500 → 1600×900)')
  })

  test('손대지 않았으면 아무것도 알리지 않는다', () => {
    const line = describeResize({
      file: new File([], 'voice.mp3'),
      originalBytes: 100,
      resultBytes: 100,
      changed: false,
      note: null,
    })
    expect(line).toBeNull()
  })

  test('실패해서 원본으로 갔으면 그렇게 알린다', () => {
    const line = describeResize({
      file: new File([], 'main.jpeg'),
      originalBytes: 17_180_000,
      resultBytes: 17_180_000,
      changed: false,
      note: '실패',
    })
    expect(line).toBe('크기를 줄이지 못해 원본으로 올립니다 (16.4MB)')
  })
})

describe('resizeForUpload', () => {
  test('오디오는 손대지 않고 그대로 돌려준다', async () => {
    const file = new File([new Uint8Array(10)], 'voice.mp3', { type: 'audio/mpeg' })
    const result = await resizeForUpload(file)
    expect(result.file).toBe(file)
    expect(result.changed).toBe(false)
    expect(result.note).toBeNull()
  })

  test('SVG도 그대로 돌려준다', async () => {
    const file = new File([new Uint8Array(10)], 'icon.svg', { type: 'image/svg+xml' })
    const result = await resizeForUpload(file)
    expect(result.file).toBe(file)
    expect(result.changed).toBe(false)
  })
})
```

- [ ] **Step 2: 테스트 실행해서 실패 확인**

Run: `npm --prefix admin run test`
Expected: FAIL — `formatBytes`, `describeResize`, `resizeForUpload` 가 export되지 않음

- [ ] **Step 3: 구현 추가**

`admin/src/imageResize.ts` 끝에 덧붙인다.

```ts
export interface ResizeResult {
  /** 리사이즈된 파일, 또는 손대지 않은 원본. */
  file: File
  originalBytes: number
  resultBytes: number
  changed: boolean
  /** 사람에게 보여줄 설명. 손대지 않았으면 null, 실패했으면 '실패'. */
  note: string | null
}

export function formatBytes(n: number): string {
  if (n >= 1024 * 1024) return `${(n / 1024 / 1024).toFixed(1)}MB`
  return `${(n / 1024).toFixed(1)}KB`
}

/** 업로더가 보여줄 한 줄. 알릴 게 없으면 null. */
export function describeResize(r: ResizeResult): string | null {
  if (r.note === '실패') {
    return `크기를 줄이지 못해 원본으로 올립니다 (${formatBytes(r.originalBytes)})`
  }
  if (!r.changed) return null
  return `${formatBytes(r.originalBytes)} → ${formatBytes(r.resultBytes)} (${r.note})`
}

function untouched(file: File): ResizeResult {
  return { file, originalBytes: file.size, resultBytes: file.size, changed: false, note: null }
}

/**
 * 업로드 직전에 파일 크기를 줄인다.
 *
 * 예외를 밖으로 내보내지 않는다. 리사이즈가 안 된다고 관리자가 일을 못 하게
 * 되면 안 되므로, 무슨 일이 있어도 업로드할 파일을 돌려준다.
 */
export async function resizeForUpload(file: File): Promise<ResizeResult> {
  if (shouldSkipResize(file.type)) return untouched(file)

  try {
    const bytes = new Uint8Array(await file.arrayBuffer())
    const bitmap = await createImageBitmap(new Blob([bytes], { type: file.type }))
    const { width, height } = bitmap
    const target = targetSize(width, height)

    // 이미 작은 WebP를 다시 인코딩하면 화질만 깎인다. 애니메이션 판정보다 앞에
    // 두어, 잘 줄여 둔 애니 WebP가 무거운 경로를 타지 않게 한다.
    const alreadySmallWebp =
      file.type === 'image/webp' && target.width === width && target.height === height
    if (alreadySmallWebp) {
      bitmap.close()
      return untouched(file)
    }

    if (hasAnimationChunk(bytes, file.type)) {
      bitmap.close()
      // Task 4에서 wasm-vips로 채운다.
      return untouched(file)
    }

    const canvas = new OffscreenCanvas(target.width, target.height)
    const ctx = canvas.getContext('2d')
    if (!ctx) throw new Error('2d 컨텍스트를 만들 수 없습니다')
    ctx.drawImage(bitmap, 0, 0, target.width, target.height)
    bitmap.close()

    const blob = await canvas.convertToBlob({ type: 'image/webp', quality: STILL_QUALITY })
    // 줄인 결과가 더 크면 의미가 없다. 원본을 쓴다.
    if (blob.size >= file.size) return untouched(file)

    const out = new File([blob], withWebpExtension(file.name), { type: 'image/webp' })
    return {
      file: out,
      originalBytes: file.size,
      resultBytes: out.size,
      changed: true,
      note: `${width}×${height} → ${target.width}×${target.height}`,
    }
  } catch {
    return { file, originalBytes: file.size, resultBytes: file.size, changed: false, note: '실패' }
  }
}
```

- [ ] **Step 4: 테스트 실행해서 통과 확인**

Run: `npm --prefix admin run test`
Expected: PASS, 19 passed

`resizeForUpload`의 이미지 경로는 `createImageBitmap`/`OffscreenCanvas`가 필요해 node 환경에서 돌지 않는다. 위 테스트가 통과 경로만 다루는 것은 의도적이다. 실제 변환은 Task 6의 수동 확인에서 본다.

- [ ] **Step 5: 타입 검사**

Run: `npm --prefix admin run build`
Expected: 오류 없이 빌드 성공

- [ ] **Step 6: 커밋**

```bash
git add admin/src/imageResize.ts admin/src/imageResize.test.ts
git commit -m "feat: 정지 이미지를 업로드 전에 WebP로 줄인다"
```

---

### Task 4: 움짤 경로 (wasm-vips)

**Files:**
- Modify: `admin/package.json`, `admin/src/imageResize.ts`

**Interfaces:**
- Consumes: Task 3의 `resizeForUpload` 내부 애니메이션 분기
- Produces: 없음 (같은 `resizeForUpload` 계약을 유지한다)

이 태스크는 이 계획에서 **유일하게 외부 라이브러리 동작이 불확실한 지점**이다. 스펙의 "남는 위험"에 적힌 대로, 통합이 막히면 후퇴 경로가 정해져 있다.

- [ ] **Step 1: wasm-vips 설치**

```bash
npm --prefix admin install wasm-vips
```

- [ ] **Step 2: 최소 변환이 실제로 되는지 먼저 확인 (스파이크)**

관리자 웹을 `npm --prefix admin run dev`로 띄우고, 브라우저 콘솔에서 아래를 실행한다. 실제 애니 GIF 파일을 파일 입력으로 골라 `f`에 담는다.

```js
const Vips = (await import('wasm-vips')).default
const vips = await Vips({ dynamicLibraries: [] })
const buf = new Uint8Array(await f.arrayBuffer())
const im = vips.Image.newFromBuffer(buf, '', { access: 'sequential', n: -1 })
const out = im.thumbnailImage(1600, { size: 'down' })
const webp = out.writeToBuffer('.webp', { Q: 75 })
console.log(buf.length, '→', webp.length)
```

확인할 것 두 가지:
1. 오류 없이 버퍼가 나오는가
2. 나온 버퍼에 `ANMF`가 여러 개 있는가 (= 애니메이션이 살아 있는가)

두 번째는 이렇게 센다:

```js
let c = 0
for (let i = 0; i + 3 < webp.length; i++)
  if (webp[i]===0x41&&webp[i+1]===0x4e&&webp[i+2]===0x4d&&webp[i+3]===0x46) c++
console.log('프레임 수', c)
```

**여기서 막히면 멈추고 사람에게 알린다.** `SharedArrayBuffer` 관련 오류가 나면 단일 스레드 빌드를 시도하고, 그래도 안 되면 아래 후퇴 경로를 택한다.

**후퇴 경로:** `wasm-vips`를 제거하고, 애니메이션은 원본을 통과시키되 2MB를 넘으면 경고를 띄운다. `describeResize`에 분기를 하나 더한다: `note === '움짤원본'`이면 `"움짤은 자동으로 줄이지 않습니다. 2.8MB — 미리 변환해 올리면 더 빠릅니다"`. 이 경우 Task 4의 나머지 스텝은 건너뛰고 Task 5로 간다.

- [ ] **Step 3: 스파이크에서 확인된 API로 애니메이션 분기 구현**

`admin/src/imageResize.ts`의 애니메이션 분기를 바꾼다. Step 2에서 실제로 동작한 호출 형태를 그대로 옮긴다.

```ts
    if (hasAnimationChunk(bytes, file.type)) {
      bitmap.close()
      const blob = await resizeAnimated(bytes, target.width)
      if (blob.size >= file.size) return untouched(file)
      const out = new File([blob], withWebpExtension(file.name), { type: 'image/webp' })
      return {
        file: out,
        originalBytes: file.size,
        resultBytes: out.size,
        changed: true,
        note: `${width}×${height} → ${target.width}×${target.height}`,
      }
    }
```

파일 끝에 변환 함수를 둔다.

```ts
/**
 * 움짤을 프레임을 유지한 채 줄인다.
 *
 * wasm-vips는 몇 MB짜리 WASM이라 정적으로 묶으면 정지 이미지 한 장 올릴 때도
 * 받아야 한다. 애니메이션 파일을 고른 순간에만 동적으로 가져온다.
 */
async function resizeAnimated(bytes: Uint8Array, width: number): Promise<Blob> {
  const Vips = (await import('wasm-vips')).default
  const vips = await Vips({ dynamicLibraries: [] })
  const image = vips.Image.newFromBuffer(bytes, '', { access: 'sequential', n: -1 })
  const thumb = image.thumbnailImage(width, { size: 'down' })
  const webp = thumb.writeToBuffer('.webp', { Q: ANIMATED_QUALITY })
  return new Blob([webp], { type: 'image/webp' })
}
```

- [ ] **Step 4: 기존 테스트가 여전히 통과하는지 확인**

Run: `npm --prefix admin run test`
Expected: PASS, 19 passed (판정 함수는 바뀌지 않았다)

- [ ] **Step 5: 빌드로 타입과 번들 확인**

Run: `npm --prefix admin run build`
Expected: 빌드 성공. `wasm-vips`가 **별도 청크**로 분리되어야 한다. 메인 청크 크기가 Task 3 시점과 비슷하면 지연 로딩이 제대로 걸린 것이다.

- [ ] **Step 6: 커밋**

```bash
git add admin/package.json admin/package-lock.json admin/src/imageResize.ts
git commit -m "feat: 움짤도 프레임을 유지한 채 줄인다"
```

---

### Task 5: 업로더에 연결

**Files:**
- Modify: `admin/src/components/ImageUploader.tsx`

**Interfaces:**
- Consumes: Task 3의 `resizeForUpload`, `describeResize`
- Produces: 없음

- [ ] **Step 1: import와 상태 추가**

`admin/src/components/ImageUploader.tsx` 맨 위 import에 한 줄 더한다.

```ts
import { describeResize, resizeForUpload } from '../imageResize'
```

컴포넌트 안 `const [error, setError] = useState<string | null>(null)` 아래에 한 줄 더한다.

```ts
  const [resizeNote, setResizeNote] = useState<string | null>(null)
```

- [ ] **Step 2: handleChange에서 리사이즈를 거치게 한다**

`handleChange` 안에서 `setError(null)` 다음에 `setResizeNote(null)`을 더하고, 확장자를 뽑기 전에 리사이즈를 넣는다. 아래가 바뀐 뒤의 `try` 블록 전체다.

```ts
    try {
      // 원본을 그대로 올리면 8000×4500짜리 16MB 이미지가 Storage에 들어간다.
      // 실패해도 원본으로 진행하므로 업로드가 막히지는 않는다.
      const resized = await resizeForUpload(file)
      setResizeNote(describeResize(resized))
      const upload = resized.file

      // 확장자가 없는 파일도 있다. 그럴 때 "themes/x/main.undefined"가 되면
      // 나중에 무슨 파일인지 알 수 없어진다.
      const ext = upload.name.includes('.') ? upload.name.split('.').pop()!.toLowerCase() : 'bin'
      const fileRef = ref(storage, `${storagePath}.${ext}`)
      // contentType을 명시한다. 빠뜨리면 브라우저가 못 알아본 파일이
      // application/octet-stream으로 올라가 앱에서 이미지로 안 읽힌다.
      await uploadBytes(fileRef, upload, {
        cacheControl: STORAGE_CACHE_CONTROL,
        ...(upload.type ? { contentType: upload.type } : {}),
      })
      const url = await getDownloadURL(fileRef)
      onUploaded(url)
    } catch (e) {
```

`catch` 블록의 `file.size`, `file.type`은 원본 기준이 맞으므로 그대로 둔다.

- [ ] **Step 3: 결과 줄을 화면에 보여준다**

`return` 안 `{error && <span className="error-text">{error}</span>}` 바로 위에 넣는다.

```tsx
      {resizeNote && <span className="hint-text">{resizeNote}</span>}
```

`admin/src/App.css`에 `.hint-text`가 없으면 `.error-text` 근처에 더한다.

```css
.hint-text {
  font-size: 0.8rem;
  opacity: 0.7;
}
```

- [ ] **Step 4: 타입 검사와 빌드**

Run: `npm --prefix admin run build`
Expected: 빌드 성공

- [ ] **Step 5: 커밋**

```bash
git add admin/src/components/ImageUploader.tsx admin/src/App.css
git commit -m "feat: 업로드 전에 이미지를 줄이고 결과를 보여준다"
```

---

### Task 6: 수동 검증

**Files:** 없음 (확인만)

**Interfaces:**
- Consumes: Task 1~5 전부
- Produces: 없음

자동 테스트로 덮을 수 없는 부분이다. 브라우저 API와 실제 Storage에 의존한다.

- [ ] **Step 1: 관리자 웹을 띄운다**

Run: `npm --prefix admin run dev`

- [ ] **Step 2: 정지 이미지 확인**

큰 JPEG(가능하면 3000px 이상)을 테마 이미지로 올린다.

확인할 것:
- 업로드 버튼 아래에 `... → ... (....×.... → 1600×...)` 줄이 뜬다
- Firebase 콘솔에서 Storage 파일의 `contentType`이 `image/webp`, 경로가 `.webp`로 끝난다
- 앱에서 그 테마 이미지가 정상으로 보인다

- [ ] **Step 3: 움짤 확인**

애니메이션 GIF를 올린다. (Task 4에서 후퇴 경로를 택했다면 경고 문구만 확인하고 넘어간다.)

확인할 것:
- 크기가 줄었다는 줄이 뜬다
- 앱에서 **실제로 움직인다**. 정지 첫 프레임만 보이면 실패다

앱에서 움직이는지 확인하는 방법 — 에뮬레이터에서 연속 캡처 후 해당 영역만 잘라 해시를 비교한다.

```bash
ADB="/c/Users/user/AppData/Local/Android/Sdk/platform-tools/adb.exe"
for i in 1 2 3; do "$ADB" -s emulator-5554 exec-out screencap -p > anim_$i.png; done
```

세 장의 해당 영역이 서로 다르면 애니메이션이 도는 것이다.

- [ ] **Step 4: 오디오가 멀쩡한지 확인 (회귀 방지)**

목소리 음원(mp3)을 올린다.

확인할 것:
- 리사이즈 줄이 **뜨지 않는다**
- Storage에 `.mp3`로 올라가고 `contentType`이 `audio/mpeg`이다
- 앱에서 그 목소리가 재생된다

이 스텝을 건너뛰면 안 된다. `ImageUploader`는 이미지 전용이 아니고, 오디오를 망가뜨리는 것이 이 변경의 가장 큰 위험이다.

- [ ] **Step 5: 배포**

```bash
npm --prefix admin run build
firebase deploy --only hosting
```
