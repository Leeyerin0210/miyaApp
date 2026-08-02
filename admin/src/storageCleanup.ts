import { deleteObject, ref } from 'firebase/storage'
import { storage } from './firebase'

/**
 * 더 이상 참조되지 않는 Storage 파일을 지운다.
 *
 * Firestore 문서만 지우면 실제 파일이 버킷에 남아 계속 요금이 붙는다.
 *
 * `nextUrl`을 넘기면 **경로가 같을 때 지우지 않는다.** 같은 확장자로 교체하면
 * 업로드가 같은 경로를 덮어쓰고 URL의 `?v=`만 달라지는데, 이때 옛 URL로 지우면
 * 방금 올린 파일이 사라진다. 확장자가 바뀌어 경로가 달라진 경우에만 옛 파일을
 * 정리한다. 비교는 쿼리를 뗀 `fullPath`로 하므로 `?v=` 차이에 속지 않는다.
 *
 * 실패는 삼킨다 — 파일이 이미 없거나 권한이 없더라도 문서 삭제는 진행돼야 한다.
 */
export async function deleteStorageFileIfUnused(
  previousUrl: string | undefined | null,
  nextUrl?: string | null,
): Promise<void> {
  if (!previousUrl) return
  try {
    const previousRef = ref(storage, previousUrl)
    if (nextUrl) {
      const nextRef = ref(storage, nextUrl)
      if (previousRef.fullPath === nextRef.fullPath) return
    }
    await deleteObject(previousRef)
  } catch {
    // 이미 삭제됐거나 접근할 수 없는 파일 — 호출자의 흐름을 막지 않는다.
  }
}
