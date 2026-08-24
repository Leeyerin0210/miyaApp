import { useRef, useState, type MouseEvent } from 'react'
import { guideRect, toFocus, type Focus } from '../videoFocus'
import { useStorageObjectUrl } from './useStorageObjectUrl'

interface VideoFocusModalProps {
  videoUrl: string
  focus: Focus
  onSave: (focus: Focus) => void
  onCancel: () => void
}

/**
 * 영상에서 화면 가운데에 둘 지점을 고른다.
 *
 * 앱은 영상을 늘리지 않고 잘라 채우므로, 기기 비율에 따라 좌우나 위아래가
 * 잘린다. 여기서 찍은 점이 가능한 한 가운데에 오도록 잘린다.
 *
 * 겹쳐 그리는 사각형은 가장 세로로 긴 기기에서 보일 범위다. 거기서 잘리지
 * 않으면 다른 기기에서도 잘리지 않는다.
 */
export function VideoFocusModal({ videoUrl, focus, onSave, onCancel }: VideoFocusModalProps) {
  const [current, setCurrent] = useState<Focus>(focus)
  const [size, setSize] = useState({ width: 0, height: 0 })
  const stageRef = useRef<HTMLDivElement>(null)
  // 목록과 달리 곧바로 받는다 — 초점을 찍으려고 일부러 연 창이라 기다림이 곧 목적이다.
  const objectUrl = useStorageObjectUrl(videoUrl)

  function handleClick(e: MouseEvent<HTMLDivElement>) {
    const box = stageRef.current?.getBoundingClientRect()
    if (!box) return
    setCurrent(toFocus(e.clientX - box.left, e.clientY - box.top, box.width, box.height))
  }

  // 미리보기에 보이는 크기로 겹쳐 그린다. 영상 원본 픽셀이 아니라 CSS 좌표와
  // 맞춰야 사각형이 제자리에 놓인다.
  const guide = guideRect(size.width, size.height, current)

  return (
    <div className="modal-backdrop" onClick={onCancel}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <h3>가운데에 둘 지점을 찍어 주세요</h3>
        <p className="hint">
          네모가 가장 세로로 긴 기기에서 보이는 범위입니다. 얼굴이 그 안에 들어오게 찍으세요.
        </p>
        <div
          className="video-stage"
          ref={stageRef}
          onClick={handleClick}
          style={{ cursor: 'crosshair' }}
        >
          {objectUrl ? (
            <video
              src={objectUrl}
              muted
              playsInline
              onLoadedMetadata={(e) => {
                const el = e.currentTarget
                setSize({ width: el.clientWidth, height: el.clientHeight })
              }}
            />
          ) : (
            <p className="hint">영상을 받는 중…</p>
          )}
          {size.width > 0 && (
            <>
              <div
                className="video-guide"
                style={{ left: guide.x, top: guide.y, width: guide.width, height: guide.height }}
              />
              <div
                className="video-focus-dot"
                style={{ left: current.x * size.width, top: current.y * size.height }}
              />
            </>
          )}
        </div>
        <div className="modal-actions">
          <button className="btn" onClick={onCancel}>
            취소
          </button>
          <button className="btn btn--primary" onClick={() => onSave(current)}>
            저장
          </button>
        </div>
      </div>
    </div>
  )
}
