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
