/**
 * 업로드 직전 이미지 축소.
 *
 * 관리자 웹은 고른 파일을 그대로 올렸고, 그래서 기본 테마 이미지가 8000×4500,
 * 16.38MB짜리 JPEG으로 올라가 있었다. 모든 유저가 홈 첫 진입에 받는 파일이다.
 * 같은 그림을 1600×900 WebP로 만들면 0.11MB이고 육안 차이가 없다.
 *
 * 판정 부분만 순수 함수로 떼어 둔 이유는 단위 테스트를 위해서다. 실제 변환은
 * createImageBitmap·OffscreenCanvas·wasm-vips에 기대므로 브라우저에서만 돈다.
 */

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
    if (
      bytes[i] === 0x41 &&
      bytes[i + 1] === 0x4e &&
      bytes[i + 2] === 0x4d &&
      bytes[i + 3] === 0x46
    ) {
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
      const blob = await resizeAnimated(bytes, target.width)
      // GIF는 크기를 안 줄여도 WebP로 바꾸는 것만으로 3배가 넘게 작아진다.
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

/**
 * 움짤을 프레임을 유지한 채 줄인다.
 *
 * wasm-vips는 몇 MB짜리 WASM이라 정적으로 묶으면 정지 이미지 한 장 올릴 때도
 * 받아야 한다. 애니메이션 파일을 고른 순간에만 동적으로 가져온다.
 *
 * 로더 옵션 "n=-1"이 전 프레임을 세로로 쌓아 하나의 이미지로 읽는다. 옵션
 * 객체가 아니라 문자열로 주는 이유는 wasm-vips의 타입 정의에 n이 없어서다.
 * 이 상태에서 thumbnailImage에 목표 너비만 주면 libvips가 페이지 높이를
 * 알아서 맞춘다.
 */
async function resizeAnimated(bytes: Uint8Array, width: number): Promise<Blob> {
  const Vips = (await import('wasm-vips')).default
  const vips = await Vips({ dynamicLibraries: [] })
  const image = vips.Image.newFromBuffer(bytes, 'n=-1', { access: 'sequential' })
  const thumb = image.thumbnailImage(width, { size: 'down' })
  const webp = thumb.writeToBuffer('.webp', { Q: ANIMATED_QUALITY })
  // vips가 돌려주는 Uint8Array는 ArrayBufferLike를 물고 있어 그대로 Blob에
  // 넣을 수 없다. ArrayBuffer를 확실히 쥔 사본으로 옮긴다.
  const copy = new Uint8Array(webp.byteLength)
  copy.set(webp)
  return new Blob([copy.buffer], { type: 'image/webp' })
}

/** 잠긴 스킨의 미리보기 표지에서 긴 변의 픽셀. 흐려서 내보내므로 작아도 충분하다. */
export const PREVIEW_EDGE = 480
/** 미리보기 표지에 거는 블러 반경(px). */
export const PREVIEW_BLUR_PX = 12

/** 미리보기 표지 크기. 긴 변을 480에 맞추고 비율은 유지하며 확대는 하지 않는다. */
export function previewSize(w: number, h: number): { w: number; h: number } {
  const t = targetSize(w, h, PREVIEW_EDGE)
  return { w: t.width, h: t.height }
}

/**
 * 이 컨텍스트가 캔버스 블러(`filter`)를 실제로 지원하는가.
 *
 * 전역 CanvasRenderingContext2D가 아니라 실제로 그릴 컨텍스트의 프로토타입을 본다.
 * 옛 Safari는 일반 캔버스에는 filter가 있어도 OffscreenCanvas 컨텍스트에는 없다. 없는
 * 속성에 값을 넣으면 인스턴스에 그냥 붙어 읽어도 같은 값이 나오므로, 인스턴스는 보지 않는다.
 */
export function supportsCanvasBlur(ctx: object): boolean {
  return 'filter' in Object.getPrototypeOf(ctx)
}

/**
 * 잠긴 스킨용 공개 미리보기를 만든다. 긴 변 480px, 블러 12px, WebP.
 *
 * 원본을 알아볼 수 없을 만큼 흐리고 작게 만들어 잠금 파일 없이도 갤러리에 보여 줄 수 있다.
 * 캔버스가 필요해 브라우저에서만 돈다(단위 테스트 대상은 previewSize·supportsCanvasBlur).
 */
export async function makePreviewCover(file: Blob): Promise<Blob> {
  const bitmap = await createImageBitmap(file)
  try {
    const { w, h } = previewSize(bitmap.width, bitmap.height)
    const canvas = new OffscreenCanvas(w, h)
    const ctx = canvas.getContext('2d')
    if (!ctx) throw new Error('2d 컨텍스트를 만들 수 없습니다')
    // 블러를 지원하지 않는 브라우저는 filter를 무시한다. 흐리지 않은 표지가 공개되면
    // 잠금이 무의미하므로, 그리기 전에 막는다.
    if (!supportsCanvasBlur(ctx)) {
      throw new Error('이 브라우저는 캔버스 블러를 지원하지 않습니다 (Chrome에서 시도하세요)')
    }
    ctx.filter = `blur(${PREVIEW_BLUR_PX}px)`
    ctx.drawImage(bitmap, 0, 0, w, h)
    return await canvas.convertToBlob({ type: 'image/webp', quality: STILL_QUALITY })
  } finally {
    bitmap.close()
  }
}
