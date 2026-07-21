export interface ThemeDoc {
  id: string
  name: string
  mainImage?: string
  fontType: 'GOTHIC' | 'DEFAULT'
  primaryLight: string
  primaryDark: string
  unlockMethod?: 'code'
  isDefault: boolean
  order: number
}

export const EMPTY_THEME: Omit<ThemeDoc, 'id'> = {
  name: '',
  fontType: 'DEFAULT',
  primaryLight: '#C5A059',
  primaryDark: '#D9B978',
  isDefault: false,
  order: 0,
}
