import './fonts.css'

/** 캔버스가 쓰는 폰트. 하나라도 없으면 결과물이 조용히 망가진다. */
export const SCHEDULE_FONTS = ['BMJUA', 'SBAggroL', 'BlackHanSans'] as const

/**
 * 없는 폰트의 이름을 돌려준다.
 *
 * `check`를 주입받는 이유는 테스트 때문이다. jsdom에는 document.fonts가 없다.
 */
export function missingFonts(check: (spec: string) => boolean): string[] {
  return SCHEDULE_FONTS.filter((name) => !check(`16px ${name}`))
}

/**
 * 폰트를 모두 불러오고, 그래도 없는 것이 있으면 이름을 돌려준다.
 *
 * 캔버스는 없는 폰트를 요구하면 예외를 던지지 않고 기본 폰트로 그린다. 그래서
 * 호출한 쪽이 이 결과를 보고 다운로드를 막아야 한다.
 */
export async function loadScheduleFonts(): Promise<string[]> {
  await Promise.all(SCHEDULE_FONTS.map((name) =>
    document.fonts.load(`16px ${name}`).catch(() => undefined)))
  return missingFonts((spec) => document.fonts.check(spec))
}
