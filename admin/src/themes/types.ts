/**
 * 테마의 글꼴.
 *
 * `ghana`·`pretendard`·`heir`는 앱에 들어 있는 글꼴이라 바로 바뀐다. `custom`은
 * 여기서 올린 파일(`fontUrl`, 굵은 글씨는 `fontBoldUrl`)을 앱이 처음 한 번 받아 쓴다.
 * 앱이 모르는 값이거나 custom인데 파일이 없으면 앱은 가나초콜릿으로 그린다
 * (app/.../data/repository/ThemeDocMapping.kt의 themeFontOf).
 */
export type ThemeFontKey = 'ghana' | 'pretendard' | 'heir' | 'custom'

export const THEME_FONT_OPTIONS: { value: ThemeFontKey; label: string }[] = [
  { value: 'ghana', label: '가나초콜릿 (기본)' },
  { value: 'pretendard', label: 'Pretendard' },
  { value: 'heir', label: '빛의 계승자' },
  { value: 'custom', label: '직접 올리기' },
]

export function themeFontLabel(theme: Pick<ThemeDoc, 'font'>): string {
  return THEME_FONT_OPTIONS.find((o) => o.value === theme.font)?.label ?? '가나초콜릿 (기본)'
}

/**
 * 앱 외형(이미지·색·글꼴)만 정한다. 목소리·영상은 보이스팩(voicePacks)에 둔다.
 */
export interface ThemeDoc {
  id: string
  name: string
  mainImage?: string
  /**
   * 잠긴 스킨의 공개 미리보기(`themes/{id}/cover`, 블러). 메타데이터를 찍지 않아 누구나 읽는다.
   * 없으면 앱이 mainImage로 폴백한다.
   */
  coverImage?: string
  /** 구독 N개월부터 쓸 수 있다. 없거나 0이면 모두에게 공개. */
  /** coverImage를 관리자 웹이 자동으로 만들었는가. 직접 올린 표지(false·없음)는 덮어쓰지 않는다. */
  coverAuto?: boolean
  minSubMonth?: number
  font: ThemeFontKey
  /** font가 custom일 때 쓰는 보통 굵기 파일. */
  fontUrl?: string
  /** font가 custom일 때 쓰는 굵은 파일. 없으면 앱이 보통 굵기를 두껍게 그린다. */
  fontBoldUrl?: string
  primaryLight: string
  primaryDark: string
  /**
   * 켜 두면 앱 갤러리에 나오지 않는다. 표지를 채우는 동안 쓴다.
   *
   * **서버가 가리는 것이 아니다.** 보안 규칙은 로그인한 요청에 테마를 전부
   * 내보내고, 앱이 이 필드를 보고 걸러낸다. 그러니 "아직 보여 줄 때가 아닌 것"에만
   * 쓸 수 있고, 감춰야 할 것을 맡길 수는 없다.
   */
  draft?: boolean
  isDefault: boolean
  order: number
}

export const EMPTY_THEME: Omit<ThemeDoc, 'id'> = {
  name: '',
  font: 'ghana',
  primaryLight: '#C5A059',
  primaryDark: '#D9B978',
  draft: false,
  isDefault: false,
  order: 0,
}

const FONT_KEYS = new Set<string>(THEME_FONT_OPTIONS.map((o) => o.value))

/**
 * 읽어 온 문서를 폼이 다루는 모양으로 맞춘다.
 *
 * 옛 문서에는 `font`가 없고 대신 `fontType`(앱이 보지 않던 값)과 `kind`가 있다.
 * 둘 다 떨궈서 저장 때 지워지게 한다 — 저장은 문서를 통째로 덮어쓴다.
 */
export function normalizeTheme(raw: Partial<ThemeDoc> & Record<string, unknown>): Omit<ThemeDoc, 'id'> {
  // eslint-disable-next-line @typescript-eslint/no-unused-vars
  const { fontType: _fontType, kind: _kind, id: _id, ...rest } = raw
  return {
    ...EMPTY_THEME,
    ...rest,
    font: FONT_KEYS.has(raw.font as string) ? (raw.font as ThemeFontKey) : 'ghana',
    draft: raw.draft === true,
  }
}
