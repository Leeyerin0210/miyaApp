import { useStorageObjectUrl } from './useStorageObjectUrl'

interface StorageImageProps {
  /** Storage 파일 URL. 비어 있으면 아무것도 그리지 않는다. */
  url: string | undefined | null
  className?: string
  alt?: string
}

/**
 * Storage 이미지를 인증된 요청으로 받아 보여 준다.
 *
 * 배경으로 깔아야 하는 자리에서는 이 컴포넌트 대신 [useStorageObjectUrl]을 직접
 * 쓴다 — 왜 그냥 URL을 넣으면 안 되는지는 그쪽에 적어 뒀다.
 */
export function StorageImage({ url, className, alt = '' }: StorageImageProps) {
  const objectUrl = useStorageObjectUrl(url)

  if (!objectUrl) return null
  return <img className={className} src={objectUrl} alt={alt} />
}
