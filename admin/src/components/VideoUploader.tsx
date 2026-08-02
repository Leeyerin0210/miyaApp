import { useState, type ChangeEvent } from 'react'
import { ref, uploadBytes } from 'firebase/storage'
import { storage, STORAGE_CACHE_CONTROL } from '../firebase'
import { buildStorageUrl } from '../storageUrl'

/** 앱의 VideoAlarmLimits와 같은 값이어야 한다. */
export const MAX_DURATION_SEC = 30
export const MAX_BYTES = 20 * 1024 * 1024

interface VideoUploaderProps {
  storagePath: string
  currentUrl?: string
  onUploaded: (url: string, durationSec: number) => void
}

/** 파일에서 재생 길이(초)를 읽는다. 메타데이터를 못 읽으면 reject. */
function readDuration(file: File): Promise<number> {
  return new Promise((resolve, reject) => {
    const el = document.createElement('video')
    el.preload = 'metadata'
    const url = URL.createObjectURL(file)
    el.onloadedmetadata = () => {
      URL.revokeObjectURL(url)
      resolve(Math.ceil(el.duration))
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
 */
export function VideoUploader({ storagePath, currentUrl, onUploaded }: VideoUploaderProps) {
  const [uploading, setUploading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function handleChange(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    if (!file) return
    setError(null)

    if (file.size > MAX_BYTES) {
      setError(`영상이 너무 큽니다 (${(file.size / 1024 / 1024).toFixed(1)}MB / 최대 20MB)`)
      e.target.value = ''
      return
    }

    setUploading(true)
    try {
      const durationSec = await readDuration(file)
      if (durationSec > MAX_DURATION_SEC) {
        setError(`영상이 너무 깁니다 (${durationSec}초 / 최대 ${MAX_DURATION_SEC}초)`)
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
      e.target.value = ''
    }
  }

  return (
    <div className="uploader">
      <span className={`btn btn--sm uploader-btn${uploading ? ' is-busy' : ''}`}>
        {uploading ? '올리는 중' : currentUrl ? '교체' : '영상 올리기'}
        <input type="file" accept="video/*" onChange={handleChange} disabled={uploading} />
      </span>
      {error && <span className="error-text">{error}</span>}
    </div>
  )
}
