import type { StorageReference } from 'firebase/storage'

/**
 * 다운로드 토큰이 붙지 않은 Storage URL을 만든다.
 *
 * 예전에는 `getDownloadURL()`이 돌려준 주소를 그대로 Firestore에 저장했다. 그
 * 주소에 붙는 `?token=`은 **보안 규칙을 통째로 우회한다** — 토큰을 가진 쪽이
 * 곧 권한을 가진 쪽이라서다. 그래서 숨김 테마의 목소리 URL이 한 줄만 새어
 * 나가도 로그인조차 필요 없이 누구나 받을 수 있었다.
 *
 * 여기서 만드는 주소는 토큰이 없다. 대신 요청에 로그인 토큰이 실려야 하고
 * (앱은 Storage SDK와 Coil 인터셉터가, 어드민은 SDK가 붙인다), 그때 비로소
 * storage.rules가 개방 여부를 보고 판정한다.
 *
 * `v`는 캐시 무효화용이다. 업로드에 `immutable` 캐시 정책을 붙이는데(§
 * STORAGE_CACHE_CONTROL), 예전에는 파일을 교체하면 토큰이 새로 발급돼 URL이
 * 저절로 달라졌다. 이제 그 효과가 없으므로 업로드 시각을 직접 박는다.
 */
export function buildStorageUrl(fileRef: StorageReference, version: number = Date.now()): string {
  const encodedPath = encodeURIComponent(fileRef.fullPath)
  return `https://firebasestorage.googleapis.com/v0/b/${fileRef.bucket}/o/${encodedPath}?alt=media&v=${version}`
}
