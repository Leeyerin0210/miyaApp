import { useState, type ChangeEvent } from 'react'
import { ref, uploadBytes, getDownloadURL } from 'firebase/storage'
import { storage, STORAGE_CACHE_CONTROL } from '../firebase'
import { describeResize, resizeForUpload } from '../imageResize'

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
        ...(upload.type ? { contentType: upload.type } : {}),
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
      {resizeNote && <span className="hint-text">{resizeNote}</span>}
      {error && <span className="error-text">{error}</span>}
    </div>
  )
}
