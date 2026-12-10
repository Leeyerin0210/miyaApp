import { useEffect, useState, type ChangeEvent } from 'react'
import { ref, uploadBytes } from 'firebase/storage'
import { storage, STORAGE_CACHE_CONTROL } from '../firebase'
import { buildStorageUrl } from '../storageUrl'
import { MAX_DURATION_SEC, needsTrim } from '../videoFocus'
import { VideoTrimModal } from './VideoTrimModal'

export const MAX_BYTES = 20 * 1024 * 1024

/**
 * 브라우저에서 줄여 볼 수 있는 원본의 상한.
 *
 * ffmpeg.wasm은 파일을 JS 메모리에 한 벌, WASM 힙에 또 한 벌 올리고 거기에
 * 디코딩 버퍼까지 얹는다. WASM32는 주소 공간이 4GB뿐이라 큰 원본은 워커가
 * 죽거나 탭이 통째로 멈춘다. 시도했다가 뻗느니 먼저 거절하고 무엇을 해야
 * 하는지 알려 주는 편이 낫다.
 *
 * 이 숫자는 아직 실측하지 않은 보수적인 어림값이다. 실제 한계를 재고 나서
 * 조정할 것.
 */
const MAX_INPUT_BYTES = 200 * 1024 * 1024

interface VideoUploaderProps {
  storagePath: string
  currentUrl?: string
  onUploaded: (url: string, durationSec: number) => void
  /** 올릴 때 함께 찍을 Storage 커스텀 메타데이터(잠금용 minSubMonth). */
  customMetadata?: Record<string, string>
  /** 업로드 중인지 알린다. 부모가 저장 버튼을 막는 데 쓴다. */
  onBusyChange?: (busy: boolean) => void
  /** 부모가 저장 중일 때 새 업로드를 막는다. */
  disabled?: boolean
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
export function VideoUploader({ storagePath, currentUrl, onUploaded, customMetadata, onBusyChange, disabled = false }: VideoUploaderProps) {
  const [uploading, setUploading] = useState(false)
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => {
    onBusyChange?.(uploading)
    // 업로드 중에 화면이 사라져도 부모의 저장 버튼이 영영 막히지 않게 한다.
    return () => onBusyChange?.(false)
  }, [uploading])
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
        ...(customMetadata ? { customMetadata } : {}),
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

    // 줄여 볼 엄두도 못 낼 크기는 먼저 돌려보낸다.
    if (file.size > MAX_INPUT_BYTES) {
      const mb = (file.size / 1024 / 1024).toFixed(0)
      const capMb = MAX_INPUT_BYTES / 1024 / 1024
      setError(
        `영상이 ${mb}MB로 너무 큽니다. 브라우저에서 줄일 수 있는 한계(${capMb}MB)를 넘습니다. ` +
          '편집 앱에서 30초 이내로 잘라 다시 올려 주세요.',
      )
      return
    }

    // 길이가 넘으면 어디부터 남길지 먼저 묻는다.
    if (needsTrim(meta.durationSec)) {
      setPending({ file, meta })
      return
    }

    // 길이는 괜찮은데 용량만 넘는 경우. 잘라 낼 것은 없고 줄이기만 하면 된다.
    // 용량 초과는 길이와 별개의 문제라, 짧은 영상도 여기서 구제되어야 한다.
    if (file.size > MAX_BYTES) {
      await processAndUpload(file, meta, 0)
      return
    }

    // 둘 다 상한 안이면 WASM을 부르지 않는다.
    await upload(file, meta.durationSec)
  }

  /**
   * 상한 안으로 들여보낸 뒤 올린다.
   *
   * [startSec]은 길이를 넘겨 잘라야 할 때만 의미가 있다. 용량만 넘는 경우에는
   * 0으로 부르고, 그러면 자르기 단계를 건너뛴다.
   */
  async function processAndUpload(file: File, meta: VideoMeta, startSec: number) {
    const cutting = needsTrim(meta.durationSec)
    setUploading(true)
    setBusyLabel(cutting ? '자르는 중' : '준비하는 중')
    try {
      // 여기서 처음 가져온다. 상한 안에 드는 영상만 올리는 동안에는 받지 않는다.
      const { trimVideo } = await import('../videoTrim')
      const result = await trimVideo(file, {
        startSec,
        needsCut: cutting,
        maxBytes: MAX_BYTES,
        videoWidth: meta.width,
        videoHeight: meta.height,
        onProgress: ({ stage, ratio }) => {
          // 복사는 금방 끝나지만 재인코딩은 몇 분이 걸릴 수 있다. 그동안
          // 멈춘 것처럼 보이지 않도록 단계와 진행률을 함께 보여 준다.
          setBusyLabel(
            stage === 'copy' ? '자르는 중' : `용량 줄이는 중 ${Math.round(ratio * 100)}%`,
          )
        },
      })
      setBusyLabel('올리는 중')
      await upload(result, Math.min(meta.durationSec, MAX_DURATION_SEC))
    } catch {
      setError('영상을 처리하지 못했습니다. 다른 파일로 시도해 주세요.')
    } finally {
      setUploading(false)
      setBusyLabel(null)
    }
  }

  async function handleTrimConfirm(startSec: number) {
    const target = pending
    setPending(null)
    if (!target) return
    await processAndUpload(target.file, target.meta, startSec)
  }

  return (
    <div className="uploader">
      <span className={`btn btn--sm uploader-btn${uploading ? ' is-busy' : ''}`}>
        {uploading ? (busyLabel ?? '올리는 중') : currentUrl ? '교체' : '영상 올리기'}
        <input type="file" accept="video/*" onChange={handleChange} disabled={uploading || disabled} />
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
