import { useStorageObjectUrl } from '../components/useStorageObjectUrl'
import type { ThemeDoc } from './types'

interface ThemePreviewProps {
  theme: Omit<ThemeDoc, 'id'>
}

/** 앱의 buildMiyaColors와 같은 고정 팔레트. */
const NEUTRALS = {
  light: {
    background: '#F5F5F5',
    surface: '#FFFFFF',
    surfaceMuted: '#EDEBE8',
    ink: '#3A3632',
    inkMuted: '#9C9892',
  },
  dark: {
    background: '#1A1A1A',
    surface: '#242424',
    surfaceMuted: '#2E2C29',
    ink: '#EDEBE8',
    inkMuted: '#8A8680',
  },
} as const

const SECONDARY_BLEND_RATIO = 0.22
const ON_PRIMARY_LUMINANCE_THRESHOLD = 0.5

function channels(hex: string): [number, number, number] {
  const h = hex.trim().replace(/^#/, '')
  if (!/^[0-9a-f]{6}$/i.test(h)) return [128, 128, 128]
  return [parseInt(h.slice(0, 2), 16), parseInt(h.slice(2, 4), 16), parseInt(h.slice(4, 6), 16)]
}

function toHex(rgb: [number, number, number]): string {
  return '#' + rgb.map((v) => Math.round(v).toString(16).padStart(2, '0')).join('')
}

/** 앱의 blend()와 같다 — sRGB 채널별 선형 보간. */
function blend(from: string, to: string, ratio: number): string {
  const a = channels(from)
  const b = channels(to)
  return toHex([0, 1, 2].map((i) => a[i] + (b[i] - a[i]) * ratio) as [number, number, number])
}

/** 앱의 Color.luminance()와 같다 — WCAG 상대 휘도. */
function luminance(hex: string): number {
  const [r, g, b] = channels(hex).map((v) => {
    const c = v / 255
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4)
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

function buildColors(primary: string, mode: 'light' | 'dark') {
  const base = NEUTRALS[mode]
  return {
    ...base,
    primary,
    secondary: blend(primary, base.background, SECONDARY_BLEND_RATIO),
    onPrimary: luminance(primary) > ON_PRIMARY_LUMINANCE_THRESHOLD ? base.ink : '#FFFFFF',
  }
}

/**
 * 테마가 정하는 색은 primaryLight·primaryDark 둘뿐이다.
 * 나머지 슬롯은 앱과 동일한 규칙으로 여기서 계산해 보여준다 —
 * 관리자가 저장 전에 실제 결과를 그대로 볼 수 있어야 한다.
 */
export function ThemePreview({ theme }: ThemePreviewProps) {
  const artUrl = useStorageObjectUrl(theme.mainImage)
  const modes = [
    { key: 'light' as const, label: 'LIGHT', primary: theme.primaryLight },
    { key: 'dark' as const, label: 'DARK', primary: theme.primaryDark },
  ]

  return (
    <div className="preview">
      <div
        className="preview-art"
        style={{
          backgroundImage: artUrl ? `url(${artUrl})` : undefined,
          // 받아 오는 중에도 브랜드 색을 깔아 둔다. 빈 자리를 두면 이미지가 없는
          // 테마처럼 보인다.
          backgroundColor: artUrl ? undefined : theme.primaryLight,
        }}
      />
      <div className="preview-split">
        {modes.map(({ key, label, primary }) => {
          const c = buildColors(primary, key)
          return (
            <div key={key} className="preview-half" style={{ background: c.background }}>
              <div className="preview-mode" style={{ color: c.inkMuted }}>
                {label}
              </div>
              <div className="preview-body">
                <div className="preview-card" style={{ background: c.surface, color: c.ink }}>
                  <div className="preview-clock">07:00</div>
                  <div className="preview-label">{theme.name || '테마 이름'}</div>
                  <div className="preview-voice" style={{ background: c.surfaceMuted, color: c.ink }}>
                    <span aria-hidden="true" style={{ color: c.secondary }}>
                      ▶
                    </span>
                    아침 인사
                  </div>
                  <div className="preview-cta" style={{ background: c.primary, color: c.onPrimary }}>
                    적용
                  </div>
                </div>
              </div>
            </div>
          )
        })}
      </div>
      <div className="preview-tokens">
        {modes.map(({ key, label, primary }) => {
          const c = buildColors(primary, key)
          return (
            <div className="preview-token" key={key}>
              <i style={{ background: c.primary }} />
              <b>{label} PRIMARY</b>
              <em>{primary}</em>
              <i style={{ background: c.secondary }} />
              <b>SECONDARY</b>
              <em>{c.secondary}</em>
            </div>
          )
        })}
      </div>
    </div>
  )
}
