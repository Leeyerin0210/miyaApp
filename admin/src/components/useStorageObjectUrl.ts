import { useEffect, useState } from 'react'
import { getBlob, ref } from 'firebase/storage'
import { storage } from '../firebase'

/**
 * Storage 파일을 인증된 요청으로 받아 blob URL로 돌려준다.
 *
 * 브라우저가 **스스로** 거는 요청에는 로그인 토큰이 실리지 않는다. `<img src>`도,
 * CSS `background-image: url(...)`도 마찬가지다. 다운로드 토큰을 없앤 뒤로는
 * storage.rules가 그런 요청을 403으로 돌려보내므로(buildStorageUrl 참고), SDK로
 * 받아 blob URL로 바꿔 끼워야 한다.
 *
 * 컴포넌트가 아니라 훅인 이유는 배경 이미지 때문이다. `<img>`로 그릴 수 없는
 * 자리 — `background-size: cover`로 잡아 둔 테마 아트 — 에서도 같은 경로를 써야
 * 하는데, 받아 오는 절차를 복사해 두면 revoke를 빠뜨린 쪽에서 blob이 샌다.
 *
 * 실패하면 조용히 null이다 — 썸네일 하나 때문에 목록이 깨지는 것보다 낫다.
 */
export function useStorageObjectUrl(url: string | undefined | null): string | null {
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

  return objectUrl
}
