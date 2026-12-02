export type ThemeKind = 'skin' | 'voicePack'

export interface ThemeDoc {
  id: string
  name: string
  mainImage?: string
  fontType: 'GOTHIC' | 'DEFAULT'
  primaryLight: string
  primaryDark: string
  /** 없으면 스킨 테마로 본다. 보이스팩은 앱 외형에 적용할 수 없다. */
  kind: ThemeKind
  /**
   * 켜 두면 앱 갤러리에 나오지 않는다. 표지와 목소리를 채우는 동안 쓴다.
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
  fontType: 'DEFAULT',
  primaryLight: '#C5A059',
  primaryDark: '#D9B978',
  kind: 'skin',
  draft: false,
  isDefault: false,
  order: 0,
}

/** 옛 문서에는 kind가 없다. 읽어 올 때 기본값을 채워 저장 시 정규화한다. */
export function normalizeTheme(raw: Partial<ThemeDoc>): Omit<ThemeDoc, 'id'> {
  return {
    ...EMPTY_THEME,
    ...raw,
    kind: raw.kind === 'voicePack' ? 'voicePack' : 'skin',
    draft: raw.draft === true,
  }
}
