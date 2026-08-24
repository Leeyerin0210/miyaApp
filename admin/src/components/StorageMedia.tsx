import { useState } from 'react'
import { useStorageObjectUrl } from './useStorageObjectUrl'

interface StorageMediaProps {
  /** Storage 파일 URL. 비어 있으면 아무것도 그리지 않는다. */
  url: string | undefined | null
  kind: 'audio' | 'video'
}

const LABEL = {
  audio: { idle: '▶ 들어보기', loading: '받는 중…' },
  video: { idle: '▶ 재생', loading: '받는 중…' },
} as const

/**
 * Storage 음원·영상을 인증된 요청으로 받아 재생한다.
 *
 * 이미지와 같은 사정이다([useStorageObjectUrl] 참고) — `<audio src>`·`<video src>`가
 * 거는 요청에도 로그인 토큰이 실리지 않아 storage.rules가 막는다.
 *
 * **누를 때까지 받지 않는다.** blob으로 바꾸려면 파일을 통째로 받아야 하는데,
 * 목록에 걸린 것을 전부 미리 받으면 테마 하나 여는 데 목소리 열 개와 20MB짜리
 * 영상들이 함께 딸려 온다. 원래 `<audio controls>`는 브라우저가 필요할 때만
 * 받았으므로, 그 성질을 여기서 손으로 되살린다.
 *
 * 그래서 재생은 스트리밍이 아니다 — 다 받은 뒤에야 열린다. 어드민에서 확인용으로
 * 한 번 듣고 마는 자리라 감수한다.
 */
export function StorageMedia({ url, kind }: StorageMediaProps) {
  const [wanted, setWanted] = useState(false)
  // 누르기 전에는 null을 넘겨 훅이 아무것도 받지 않게 둔다.
  const objectUrl = useStorageObjectUrl(wanted ? url : null)

  if (!url) return null

  if (!wanted) {
    return (
      <button type="button" className="btn btn--sm" onClick={() => setWanted(true)}>
        {LABEL[kind].idle}
      </button>
    )
  }

  if (!objectUrl) return <span className="hint-text">{LABEL[kind].loading}</span>

  // autoPlay를 붙인다. 누른 것이 곧 재생 의사이고, 다 받고 나서 한 번 더
  // 누르게 하면 기다린 보람이 없다.
  return kind === 'audio' ? (
    <audio controls autoPlay src={objectUrl} />
  ) : (
    <video controls autoPlay src={objectUrl} />
  )
}
