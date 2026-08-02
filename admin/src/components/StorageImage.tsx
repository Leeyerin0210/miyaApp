import { useEffect, useState } from 'react'
import { getBlob, ref } from 'firebase/storage'
import { storage } from '../firebase'

interface StorageImageProps {
  /** Storage 파일 URL. 비어 있으면 아무것도 그리지 않는다. */
  url: string | undefined | null
  className?: string
  alt?: string
}

/**
 * Storage 이미지를 인증된 요청으로 받아 보여 준다.
 *
 * `<img src={url}>`로는 안 된다. 브라우저가 거는 그 요청에는 로그인 토큰이 실리지
 * 않아서, 다운로드 토큰을 없앤 지금은 storage.rules가 거부한다. SDK로 받아
 * blob URL로 바꿔 끼운다.
 *
 * 실패하면 조용히 비운다 — 어드민 목록에서 썸네일 하나 때문에 화면이 깨지는
 * 것보다 낫다.
 */
export function StorageImage({ url, className, alt = '' }: StorageImageProps) {
  const [objectUrl, setObjectUrl] = useState<string | null>(null)

  useEffect(() => {
    if (!url) {
      setObjectUrl(null)
      return
    }

    let cancelled = false
    let created: string | null = null

    getBlob(ref(storage, url))
      .then((blob) => {
        if (cancelled) return
        created = URL.createObjectURL(blob)
        setObjectUrl(created)
      })
      .catch(() => {
        if (!cancelled) setObjectUrl(null)
      })

    return () => {
      // 컴포넌트가 사라지거나 url이 바뀌면 만들어 둔 blob을 반드시 놓아 준다.
      // 안 그러면 탭을 열어 둔 동안 메모리가 계속 쌓인다.
      cancelled = true
      if (created) URL.revokeObjectURL(created)
    }
  }, [url])

  if (!objectUrl) return null
  return <img className={className} src={objectUrl} alt={alt} />
}
