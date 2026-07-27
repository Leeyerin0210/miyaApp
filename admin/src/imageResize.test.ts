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
