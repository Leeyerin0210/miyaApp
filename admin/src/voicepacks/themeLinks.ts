/** 지금 있는 테마만 남긴다. 지워진 테마 ID나 필드 없음은 걸러진다. */
export function liveThemeIds(themeIds: string[] | undefined, existing: { id: string }[]): string[] {
  const live = new Set(existing.map((t) => t.id))
  return (themeIds ?? []).filter((id) => live.has(id))
}

/** 있는 테마에 하나도 연결되지 않았는가. 앱은 이런 팩을 임시로 기본 테마에 보인다. */
export function isUnlinked(themeIds: string[] | undefined, existing: { id: string }[]): boolean {
  return liveThemeIds(themeIds, existing).length === 0
}
