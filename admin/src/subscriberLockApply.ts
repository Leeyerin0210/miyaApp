import { collection, getDocs, query, where } from 'firebase/firestore'
import { ref, updateMetadata, type SettableMetadata } from 'firebase/storage'
import { db, storage } from './firebase'
import { lockMetadata } from './subscriberLock'

/** 파일 URL(또는 경로) 목록 전부에 잠금 메타데이터를 찍거나 지운다. 실패한 개수를 돌려준다. */
export async function applyLockToUrls(urls: (string | undefined)[], min: number | null): Promise<number> {
  const unique = [...new Set(urls.filter((u): u is string => !!u))]
  // null로 키를 지우는 것은 SDK가 허용하지만 타입이 string만 받는다.
  const metadata = lockMetadata(min) as unknown as SettableMetadata
  // ref()가 던져도(잘못된 URL) 한 건의 실패로 세도록 항목마다 async 안에서 만든다.
  const results = await Promise.allSettled(
    unique.map(async (u) => {
      await updateMetadata(ref(storage, u), metadata)
    }),
  )
  return results.filter((r) => r.status === 'rejected').length
}

/**
 * 보이스팩 소속 파일 URL을 Firestore에서 새로 읽는다.
 * `packId`로 묶인 문서와, 이관 전 옛 문서(`themeId`가 팩 ID와 같은 것)를 함께 본다.
 */
export async function listPackFileUrls(packId: string): Promise<string[]> {
  const urls: string[] = []
  const seen = new Set<string>()
  for (const [coll, field] of [
    ['voices', 'audioUrl'],
    ['videos', 'videoUrl'],
  ] as const) {
    for (const key of ['packId', 'themeId']) {
      const snap = await getDocs(query(collection(db, coll), where(key, '==', packId)))
      for (const d of snap.docs) {
        const url = d.get(field)
        if (seen.has(`${coll}/${d.id}`)) continue
        seen.add(`${coll}/${d.id}`)
        if (typeof url === 'string' && url) urls.push(url)
      }
    }
  }
  return urls
}
