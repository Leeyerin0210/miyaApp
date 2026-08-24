import { useEffect, useRef, useState } from 'react'
import { MAX_DURATION_SEC, maxTrimStartSec } from '../videoFocus'

interface VideoTrimModalProps {
  file: File
  durationSec: number
  onConfirm: (startSec: number) => void
  onCancel: () => void
}

/**
 * 30초를 넘는 영상에서 남길 구간의 시작 지점을 고른다.
 *
 * 슬라이더를 움직이면 미리보기가 그 지점으로 옮겨 가, 어떤 장면부터 시작하는지
 * 보고 정할 수 있다.
 */
export function VideoTrimModal({ file, durationSec, onConfirm, onCancel }: VideoTrimModalProps) {
  const [startSec, setStartSec] = useState(0)
  const videoRef = useRef<HTMLVideoElement>(null)
  const [url, setUrl] = useState('')

  // 만들기와 버리기를 한 이펙트 안에서 짝지어야 한다. useMemo로 만들어 두고
  // 이펙트에서 버리면, StrictMode가 이펙트를 두 번 돌릴 때(mount→cleanup→mount)
  // 첫 cleanup이 URL을 버린 뒤 useMemo는 다시 돌지 않아 <video>가 이미 폐기된
  // 주소를 가리킨다. 그러면 미리보기가 아무것도 뜨지 않는다.
  useEffect(() => {
    const objectUrl = URL.createObjectURL(file)
    setUrl(objectUrl)
    return () => URL.revokeObjectURL(objectUrl)
  }, [file])

  useEffect(() => {
    if (videoRef.current) videoRef.current.currentTime = startSec
  }, [startSec])

  const maxStart = maxTrimStartSec(durationSec)
  const endSec = Math.min(startSec + MAX_DURATION_SEC, Math.round(durationSec))

  return (
    <div className="modal-backdrop" onClick={onCancel}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <h3>어디부터 {MAX_DURATION_SEC}초를 남길까요?</h3>
        <p className="hint">
          원본이 {Math.round(durationSec)}초입니다. 고른 지점부터 {MAX_DURATION_SEC}초만 올라갑니다.
        </p>
        <div className="video-stage">
          {/* 빈 src는 문서 주소로 해석돼 로드 에러를 낸다. 주소가 생긴 뒤에 건다. */}
          {url && <video ref={videoRef} src={url} muted playsInline preload="metadata" />}
        </div>
        <label className="modal-range">
          시작 {startSec}초 ~ {endSec}초
          <input
            type="range"
            min={0}
            max={maxStart}
            step={1}
            value={startSec}
            onChange={(e) => setStartSec(Number(e.target.value))}
          />
        </label>
        <div className="modal-actions">
          <button className="btn" onClick={onCancel}>
            취소
          </button>
          <button className="btn btn--primary" onClick={() => onConfirm(startSec)}>
            자르고 올리기
          </button>
        </div>
      </div>
    </div>
  )
}
