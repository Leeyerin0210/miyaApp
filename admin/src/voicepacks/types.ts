/**
 * 목소리와 알람 영상의 묶음. 앱 외형은 바꾸지 않는다.
 *
 * 목소리(`voices`)와 영상(`videos`) 문서가 `packId`로 이 문서를 가리킨다.
 * 테마와 나누기 전에 만든 문서는 `themeId`만 갖고 있는데, 이관 스크립트
 * (scripts/migrate-voice-packs.mjs)가 같은 ID로 팩을 만들고 `packId`를 채운다.
 */
export interface VoicePackDoc {
  id: string
  name: string
  /** 켜 두면 앱에 나오지 않는다. 목소리를 채우는 동안 쓴다. 서버가 가리지는 않는다. */
  draft?: boolean
  order: number
  /** 구독 N개월부터 쓸 수 있다. 없거나 0이면 모두에게 공개. */
  minSubMonth?: number
  /** 이 팩을 보여 줄 테마. 없거나 비면 연결 없음 — 앱이 임시로 기본 테마에 보인다. */
  themeIds?: string[]
}

export const EMPTY_VOICE_PACK: Omit<VoicePackDoc, 'id'> = {
  name: '',
  draft: false,
  order: 0,
}

export interface VoiceDoc {
  id: string
  packId: string
  name: string
  audioUrl: string
}

export interface VideoDoc {
  id: string
  packId: string
  name: string
  videoUrl: string
  durationSec: number
  /** 화면에 채울 때 가운데에 둘 지점. 없으면 가운데로 읽는다. */
  focusX?: number
  focusY?: number
}
