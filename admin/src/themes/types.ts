export type ThemeKind = 'skin' | 'voicePack'
export type ThemeUnlockMethod = 'free' | 'code'

export interface ThemeDoc {
  id: string
  name: string
  mainImage?: string
  fontType: 'GOTHIC' | 'DEFAULT'
  primaryLight: string
  primaryDark: string
  /**
   * 반드시 저장되어야 한다.
   *
   * 앱은 갤러리 목록을 unlockMethod == 'free' 로 좁혀서 질의하는데(보안 규칙이
   * 좁히지 않은 조회를 거부한다), 이 필드가 없는 문서는 그 쿼리에 잡히지 않아
   * 갤러리에서 조용히 사라진다.
   */
  unlockMethod: ThemeUnlockMethod
  /** 없으면 스킨 테마로 본다. 보이스팩은 앱 외형에 적용할 수 없다. */
  kind: ThemeKind
  isDefault: boolean
  order: number
}

export const EMPTY_THEME: Omit<ThemeDoc, 'id'> = {
  name: '',
  fontType: 'DEFAULT',
  primaryLight: '#C5A059',
  primaryDark: '#D9B978',
  unlockMethod: 'free',
  kind: 'skin',
  isDefault: false,
  order: 0,
}

/** 옛 문서에는 unlockMethod·kind가 없다. 읽어 올 때 기본값을 채워 저장 시 정규화한다. */
export function normalizeTheme(raw: Partial<ThemeDoc>): Omit<ThemeDoc, 'id'> {
  return {
    ...EMPTY_THEME,
    ...raw,
    unlockMethod: raw.unlockMethod === 'code' ? 'code' : 'free',
    kind: raw.kind === 'voicePack' ? 'voicePack' : 'skin',
  }
}

export interface CodeDoc {
  id: string
  themeId: string
  active: boolean
}

/** 헷갈리는 글자(0/O, 1/I/L)를 뺀 문자셋. */
const CODE_ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789'

/**
 * 무작위 코드를 만든다.
 *
 * 서버가 시도 횟수를 시간당 20회로 묶지만, 코드 자체도 추측하기 어려워야 한다.
 * 10자리면 이 문자셋에서 약 31^10 가지다.
 */
export function generateCode(length = 10): string {
  const values = crypto.getRandomValues(new Uint32Array(length))
  return Array.from(values, (v) => CODE_ALPHABET[v % CODE_ALPHABET.length]).join('')
}
