import { useState, type ChangeEvent } from 'react'
import { ref, uploadBytes, getDownloadURL } from 'firebase/storage'
import { storage } from '../firebase'

interface ImageUploaderProps {
  storagePath: string // 예: "themes/theme123/main"
  currentUrl?: string
  onUploaded: (url: string) => void
  accept?: string // 예: "audio/*" — 목소리 오디오 업로드에도 이 컴포넌트를 재사용하기 위함
}

export function ImageUploader({ storagePath, currentUrl, onUploaded, accept = 'image/*' }: ImageUploaderProps) {
  const [uploading, setUploading] = useState(false)

  async function handleChange(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    if (!file) return
    setUploading(true)
    try {
      const ext = file.name.split('.').pop()
      const fileRef = ref(storage, `${storagePath}.${ext}`)
      await uploadBytes(fileRef, file)
      const url = await getDownloadURL(fileRef)
      onUploaded(url)
    } finally {
      setUploading(false)
    }
  }

  return (
    <div>
      {currentUrl && <img src={currentUrl} alt="" style={{ width: 80, height: 80, objectFit: 'cover' }} />}
      <input type="file" accept={accept} onChange={handleChange} disabled={uploading} />
      {uploading && <span> 업로드 중...</span>}
    </div>
  )
}
