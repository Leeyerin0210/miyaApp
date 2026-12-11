import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { collection, onSnapshot, orderBy, query } from 'firebase/firestore'
import { db } from '../firebase'
import type { ThemeDoc } from '../themes/types'
import { isUnlinked } from './themeLinks'
import type { VoicePackDoc } from './types'

/**
 * 보이스팩 목록. 팩마다 목소리·영상 개수를 함께 보여 준다 — 비어 있는 팩을
 * 들어가 보지 않고도 알 수 있게.
 */
export function VoicePackListPage() {
  const [packs, setPacks] = useState<VoicePackDoc[]>([])
  const [voiceCounts, setVoiceCounts] = useState<Record<string, number>>({})
  const [videoCounts, setVideoCounts] = useState<Record<string, number>>({})
  const [themes, setThemes] = useState<ThemeDoc[]>([])
  const [loaded, setLoaded] = useState(false)

  useEffect(() => {
    const unsubPacks = onSnapshot(query(collection(db, 'voicePacks'), orderBy('order')), (snap) => {
      setPacks(snap.docs.map((d) => ({ id: d.id, ...d.data() } as VoicePackDoc)))
      setLoaded(true)
    })
    const countBy = (set: (c: Record<string, number>) => void) => (snap: { docs: { data(): Record<string, unknown> }[] }) => {
      const counts: Record<string, number> = {}
      snap.docs.forEach((d) => {
        const packId = d.data().packId as string | undefined
        if (packId) counts[packId] = (counts[packId] ?? 0) + 1
      })
      set(counts)
    }
    const unsubVoices = onSnapshot(collection(db, 'voices'), countBy(setVoiceCounts))
    const unsubVideos = onSnapshot(collection(db, 'videos'), countBy(setVideoCounts))
    const unsubThemes = onSnapshot(collection(db, 'themes'), (snap) =>
      setThemes(snap.docs.map((d) => ({ id: d.id, ...d.data() } as ThemeDoc))),
    )
    return () => {
      unsubThemes()
      unsubPacks()
      unsubVoices()
      unsubVideos()
    }
  }, [])

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">보이스팩</p>
          <h1>보이스팩 · 목소리 · 영상</h1>
        </div>
        <div className="page-header-actions">
          <Link to="/voice-packs/new" className="btn btn--primary">
            새 보이스팩 만들기
          </Link>
        </div>
      </div>

      {loaded && packs.length === 0 ? (
        <div className="empty">
          <strong>아직 보이스팩이 없습니다</strong>
          <span>보이스팩을 만들고 목소리와 영상을 올리면 앱의 알람에서 고를 수 있습니다.</span>
        </div>
      ) : (
        <div className="log">
          {packs.map((pack) => (
            <Link key={pack.id} to={`/voice-packs/${pack.id}`} className="voice-row">
              <span className="voice-name">{pack.name || '(이름 없음)'}</span>
              <span className="mono">
                목소리 {voiceCounts[pack.id] ?? 0} · 영상 {videoCounts[pack.id] ?? 0}
              </span>
              <span className="mono">
                {pack.draft ? '작업 중' : '공개'} · {String(pack.order).padStart(2, '0')}
                {themes.length > 0 && isUnlinked(pack.themeIds, themes) && (
                  <span className="error-text"> · 테마 없음</span>
                )}
              </span>
            </Link>
          ))}
        </div>
      )}
    </div>
  )
}
