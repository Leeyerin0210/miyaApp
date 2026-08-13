import { useEffect, useMemo, useRef, useState } from 'react'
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
  const url = useMemo(() => URL.createObjectURL(file), [file])

  useEffect(() => () => URL.revokeObjectURL(url), [url])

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
          <video ref={videoRef} src={url} muted playsInline />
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
