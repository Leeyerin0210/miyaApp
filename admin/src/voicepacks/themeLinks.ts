type ThemeLike = { id: string; draft?: boolean; kind?: string }

/** 보이스팩을 나누기 전 themes에 들어 있던 보이스팩 문서. 앱은 테마로 보지 않는다. */
export function isLegacyVoicePackDoc(t: { kind?: string }): boolean {
  return t.kind === 'voicePack'
}

/**
 * 지금 있는 테마만 남긴다. 지워진 테마 ID나 필드 없음, 옛 보이스팩 문서는 걸러진다.
 * 작업 중(draft) 테마는 남긴다 — 미리 연결해 둘 수 있어야 한다.
 */
export function liveThemeIds(themeIds: string[] | undefined, existing: ThemeLike[]): string[] {
  const live = new Set(existing.filter((t) => !isLegacyVoicePackDoc(t)).map((t) => t.id))
  return (themeIds ?? []).filter((id) => live.has(id))
}

/**
 * 앱에 보이는 테마에 하나도 연결되지 않았는가. 앱은 작업 중(draft) 테마를 숨기므로
 * 그 테마에만 연결된 팩도 임시로 기본 테마에 보인다.
 */
export function isUnlinked(themeIds: string[] | undefined, existing: ThemeLike[]): boolean {
  return liveThemeIds(themeIds, existing.filter((t) => !t.draft)).length === 0
}
