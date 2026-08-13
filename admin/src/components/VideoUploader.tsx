import { useState, type ChangeEvent } from 'react'
import { ref, uploadBytes } from 'firebase/storage'
import { storage, STORAGE_CACHE_CONTROL } from '../firebase'
import { buildStorageUrl } from '../storageUrl'
import { MAX_DURATION_SEC, needsTrim } from '../videoFocus'
import { VideoTrimModal } from './VideoTrimModal'

export const MAX_BYTES = 20 * 1024 * 1024

interface VideoUploaderProps {
  storagePath: string
  currentUrl?: string
  onUploaded: (url: string, durationSec: number) => void
}

interface VideoMeta {
  durationSec: number
  /** 재인코딩 목표 해상도 계산에 쓴다. 못 읽으면 0. */
  width: number
  height: number
}

/** 파일에서 길이와 크기를 읽는다. 메타데이터를 못 읽으면 reject. */
function readMeta(file: File): Promise<VideoMeta> {
  return new Promise((resolve, reject) => {
    const el = document.createElement('video')
    el.preload = 'metadata'
    const url = URL.createObjectURL(file)
    el.onloadedmetadata = () => {
      URL.revokeObjectURL(url)
      resolve({
        durationSec: Math.ceil(el.duration),
        width: el.videoWidth,
        height: el.videoHeight,
      })
    }
    el.onerror = () => {
      URL.revokeObjectURL(url)
      reject(new Error('영상 정보를 읽지 못했습니다.'))
    }
    el.src = url
  })
}

/**
 * 알람 영상 업로드.
 *
 * 앱은 재생 시 파일 전체를 메모리에서 복호화하므로 용량이 곧 RAM 사용량이다.
 * 상한을 넘는 파일은 여기서 막는다 — 앱에도 같은 검사가 있지만, 올린 뒤에
 * 알람이 조용히 폴백되는 것보다 업로드 시점에 거부하는 편이 낫다.
 *
 * 길이는 거부하지 않고 자른다. 30초를 넘으면 어디부터 남길지 물은 뒤 그만큼만
 * 잘라 올린다. 그래서 올라간 파일은 항상 30초 이하이고, 앱의 길이 검사는
 * 그대로 유효하다.
 */
export function VideoUploader({ storagePath, currentUrl, onUploaded }: VideoUploaderProps) {
  const [uploading, setUploading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [pending, setPending] = useState<{ file: File; meta: VideoMeta } | null>(null)
  const [busyLabel, setBusyLabel] = useState<string | null>(null)

  async function upload(file: File, durationSec: number) {
    setUploading(true)
    try {
      if (file.size > MAX_BYTES) {
        setError(`영상이 너무 큽니다 (${(file.size / 1024 / 1024).toFixed(1)}MB / 최대 20MB)`)
        return
      }
      const ext = file.name.split('.').pop()
      const fileRef = ref(storage, `${storagePath}.${ext}`)
      await uploadBytes(fileRef, file, {
        cacheControl: STORAGE_CACHE_CONTROL,
        ...(file.type ? { contentType: file.type } : {}),
      })
      // 토큰을 발급하지 않는다(buildStorageUrl 참고).
      onUploaded(buildStorageUrl(fileRef), durationSec)
    } catch (err) {
      setError(err instanceof Error ? err.message : '업로드에 실패했습니다.')
    } finally {
      setUploading(false)
    }
  }

  async function handleChange(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return
    setError(null)

    let meta: VideoMeta
    try {
      meta = await readMeta(file)
    } catch (err) {
      setError(err instanceof Error ? err.message : '영상 정보를 읽지 못했습니다.')
      return
    }

    // 자를 필요가 없으면 WASM을 부르지 않는다. 짧은 영상만 올릴 때는 받지 않는다.
    if (!needsTrim(meta.durationSec)) {
      await upload(file, meta.durationSec)
      return
    }
    setPending({ file, meta })
  }

  async function handleTrimConfirm(startSec: number) {
    const target = pending
    setPending(null)
    if (!target) return

    setUploading(true)
    setBusyLabel('자르는 중')
    try {
      // 여기서 처음 가져온다. 짧은 영상만 올리는 동안에는 ffmpeg을 받지 않는다.
      const { trimVideo } = await import('../videoTrim')
      const trimmed = await trimVideo(target.file, {
        startSec,
        maxBytes: MAX_BYTES,
        videoWidth: target.meta.width,
        videoHeight: target.meta.height,
        onProgress: ({ stage, ratio }) => {
          // 복사는 금방 끝나지만 재인코딩은 몇 분이 걸릴 수 있다. 그동안
          // 멈춘 것처럼 보이지 않도록 단계와 진행률을 함께 보여 준다.
          setBusyLabel(
            stage === 'copy' ? '자르는 중' : `용량 줄이는 중 ${Math.round(ratio * 100)}%`,
          )
        },
      })
      setBusyLabel('올리는 중')
      await upload(trimmed, MAX_DURATION_SEC)
    } catch {
      setError('영상을 자르지 못했습니다. 다른 파일로 시도해 주세요.')
    } finally {
      setUploading(false)
      setBusyLabel(null)
    }
  }

  return (
    <div className="uploader">
      <span className={`btn btn--sm uploader-btn${uploading ? ' is-busy' : ''}`}>
        {uploading ? (busyLabel ?? '올리는 중') : currentUrl ? '교체' : '영상 올리기'}
        <input type="file" accept="video/*" onChange={handleChange} disabled={uploading} />
      </span>
      {error && <span className="error-text">{error}</span>}
      {pending && (
        <VideoTrimModal
          file={pending.file}
          durationSec={pending.meta.durationSec}
          onConfirm={handleTrimConfirm}
          onCancel={() => setPending(null)}
        />
      )}
    </div>
  )
}
