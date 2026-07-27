import { useState, type ChangeEvent } from 'react'
import { ref, uploadBytes, getDownloadURL } from 'firebase/storage'
import { storage, STORAGE_CACHE_CONTROL } from '../firebase'

interface ImageUploaderProps {
  storagePath: string // 예: "themes/theme123/main"
  currentUrl?: string
  onUploaded: (url: string) => void
  accept?: string // 예: "audio/*" — 목소리 오디오 업로드에도 이 컴포넌트를 재사용하기 위함
  label?: string
}

export function ImageUploader({
  storagePath,
  currentUrl,
  onUploaded,
  accept = 'image/*',
  label = '파일 선택',
}: ImageUploaderProps) {
  const [uploading, setUploading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function handleChange(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    if (!file) return
    setUploading(true)
    setError(null)
    try {
      // 확장자가 없는 파일도 있다. 그럴 때 "themes/x/main.undefined"가 되면
      // 나중에 무슨 파일인지 알 수 없어진다.
      const ext = file.name.includes('.') ? file.name.split('.').pop()!.toLowerCase() : 'bin'
      const fileRef = ref(storage, `${storagePath}.${ext}`)
      // contentType을 명시한다. 빠뜨리면 브라우저가 못 알아본 파일이
      // application/octet-stream으로 올라가 앱에서 이미지로 안 읽힌다.
      await uploadBytes(fileRef, file, {
        cacheControl: STORAGE_CACHE_CONTROL,
        ...(file.type ? { contentType: file.type } : {}),
      })
      const url = await getDownloadURL(fileRef)
      onUploaded(url)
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
        <img className="uploader-preview" src={currentUrl} alt="" />
      )}
      <span className={`btn btn--sm uploader-btn${uploading ? ' is-busy' : ''}`}>
        {uploading ? '올리는 중' : currentUrl ? '교체' : label}
        <input type="file" accept={accept} onChange={handleChange} disabled={uploading} />
      </span>
      {error && <span className="error-text">{error}</span>}
    </div>
  )
}
