import { useEffect, useState, type ChangeEvent } from 'react'
import { ref, uploadBytes } from 'firebase/storage'
import { storage, STORAGE_CACHE_CONTROL } from '../firebase'
import { describeResize, resizeForUpload } from '../imageResize'
import { buildStorageUrl } from '../storageUrl'
import { StorageImage } from './StorageImage'

interface ImageUploaderProps {
  storagePath: string // 예: "themes/theme123/main"
  currentUrl?: string
  onUploaded: (url: string) => void
  accept?: string // 예: "audio/*" — 목소리 오디오 업로드에도 이 컴포넌트를 재사용하기 위함
  label?: string
  /** 올릴 때 함께 찍을 Storage 커스텀 메타데이터(잠금용 minSubMonth). */
  customMetadata?: Record<string, string>
  /** 업로드 중인지 알린다. 부모가 저장 버튼을 막는 데 쓴다. */
  onBusyChange?: (busy: boolean) => void
  /** 부모가 저장 중일 때 새 업로드를 막는다. */
  disabled?: boolean
}

export function ImageUploader({
  storagePath,
  currentUrl,
  onUploaded,
  accept = 'image/*',
  label = '파일 선택',
  customMetadata,
  onBusyChange,
  disabled = false,
}: ImageUploaderProps) {
  const [uploading, setUploading] = useState(false)
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => {
    onBusyChange?.(uploading)
    // 업로드 중에 화면이 사라져도 부모의 저장 버튼이 영영 막히지 않게 한다.
    return () => onBusyChange?.(false)
  }, [uploading])
  const [error, setError] = useState<string | null>(null)
  const [resizeNote, setResizeNote] = useState<string | null>(null)

  async function handleChange(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    if (!file) return
    setUploading(true)
    setError(null)
    setResizeNote(null)
    try {
      // 원본을 그대로 올리면 8000×4500짜리 16MB 이미지가 Storage에 들어간다.
      // 실패해도 원본으로 진행하므로 업로드가 막히지는 않는다. 이미지가 아닌
      // 파일(목소리 음원 등)은 이 안에서 그대로 통과한다.
      const resized = await resizeForUpload(file)
      setResizeNote(describeResize(resized))
      const upload = resized.file

      // 확장자가 없는 파일도 있다. 그럴 때 "themes/x/main.undefined"가 되면
      // 나중에 무슨 파일인지 알 수 없어진다.
      const ext = upload.name.includes('.') ? upload.name.split('.').pop()!.toLowerCase() : 'bin'
      const fileRef = ref(storage, `${storagePath}.${ext}`)
      // contentType을 명시한다. 빠뜨리면 브라우저가 못 알아본 파일이
      // application/octet-stream으로 올라가 앱에서 이미지로 안 읽힌다.
      await uploadBytes(fileRef, upload, {
        cacheControl: STORAGE_CACHE_CONTROL,
        ...(customMetadata ? { customMetadata } : {}),
        ...(upload.type ? { contentType: upload.type } : {}),
      })
      // getDownloadURL()을 부르지 않는다. 그 호출이 곧 다운로드 토큰 발급이고,
      // 토큰이 박힌 URL은 보안 규칙을 우회한다. 자세한 사정은 buildStorageUrl 참고.
      onUploaded(buildStorageUrl(fileRef))
    } catch (e) {
      // 예전에는 원인을 버리고 "실패했습니다"만 띄웠다. 용량 때문인지 권한
      // 때문인지 알 수 없어 손댈 수가 없었다.
      const detail = e instanceof Error ? e.message : String(e)
      const sizeMb = (file.size / 1024 / 1024).toFixed(1)
      setError(`업로드 실패 (${file.type || '형식 불명'}, ${sizeMb}MB): ${detail}`)
    } finally {
      setUploading(false)
      e.target.value = ''
    }
  }

  return (
    <div className="uploader">
      {currentUrl && accept.startsWith('image') && (
        <StorageImage className="uploader-preview" url={currentUrl} />
      )}
      <span className={`btn btn--sm uploader-btn${uploading ? ' is-busy' : ''}`}>
        {uploading ? '올리는 중' : currentUrl ? '교체' : label}
        <input type="file" accept={accept} onChange={handleChange} disabled={uploading || disabled} />
      </span>
      {resizeNote && <span className="hint-text">{resizeNote}</span>}
      {error && <span className="error-text">{error}</span>}
    </div>
  )
}
