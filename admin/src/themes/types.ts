export interface ThemeModeColors {
  background: string
  surfaceA: string
  onSurfaceA: string
  surfaceB: string
  onSurfaceB: string
}

export interface ThemeDoc {
  id: string
  name: string
  mainImage?: string
  fontType: 'GOTHIC' | 'DEFAULT'
  primary: string
  secondary: string
  lightTheme: ThemeModeColors
  darkTheme: ThemeModeColors
  unlockMethod?: 'code'
  isDefault: boolean
  order: number
}

export const EMPTY_MODE_COLORS: ThemeModeColors = {
  background: '#FFFFFF',
  surfaceA: '#F5F5F5',
  onSurfaceA: '#1A1A1A',
  surfaceB: '#FFF0F0',
  onSurfaceB: '#800101',
}

export const EMPTY_THEME: Omit<ThemeDoc, 'id'> = {
  name: '',
  fontType: 'DEFAULT',
  primary: '#C5A059',
  secondary: '#800101',
  lightTheme: EMPTY_MODE_COLORS,
  darkTheme: EMPTY_MODE_COLORS,
  isDefault: false,
  order: 0,
}
