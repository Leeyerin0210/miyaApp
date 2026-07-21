import { useState, type ChangeEvent } from 'react'
import { ref, uploadBytes, getDownloadURL } from 'firebase/storage'
import { storage } from '../firebase'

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
      const ext = file.name.split('.').pop()
      const fileRef = ref(storage, `${storagePath}.${ext}`)
      await uploadBytes(fileRef, file)
      const url = await getDownloadURL(fileRef)
      onUploaded(url)
    } catch {
      setError('업로드에 실패했습니다. 다시 시도해주세요.')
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
