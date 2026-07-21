import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { collection, onSnapshot, orderBy, query } from 'firebase/firestore'
import { db } from '../firebase'
import type { ThemeDoc } from './types'

export function ThemeListPage() {
  const [themes, setThemes] = useState<ThemeDoc[]>([])
  const [loaded, setLoaded] = useState(false)

  useEffect(() => {
    const q = query(collection(db, 'themes'), orderBy('order'))
    return onSnapshot(q, (snapshot) => {
      setThemes(snapshot.docs.map((d) => ({ id: d.id, ...d.data() } as ThemeDoc)))
      setLoaded(true)
    })
  }, [])

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">테마</p>
          <h1>테마 · 목소리</h1>
        </div>
        <div className="page-header-actions">
          <Link to="/themes/new" className="btn btn--primary">
            새 테마 만들기
          </Link>
        </div>
      </div>

      {loaded && themes.length === 0 ? (
        <div className="empty">
          <strong>아직 테마가 없습니다</strong>
          <span>첫 테마를 만들면 앱에서 색과 목소리를 고를 수 있게 됩니다.</span>
        </div>
      ) : (
        <div className="theme-grid">
          {themes.map((theme) => (
            <Link key={theme.id} to={`/themes/${theme.id}`} className="theme-card">
              <div
                className={`theme-card-art${theme.mainImage ? '' : ' is-empty'}`}
                style={theme.mainImage ? { backgroundImage: `url(${theme.mainImage})` } : undefined}
              >
                {!theme.mainImage && '이미지 없음'}
                {theme.isDefault && <span className="tag tag--solid">기본</span>}
              </div>
              <div className="theme-card-seam">
                <span style={{ background: theme.primaryLight }} />
                <span style={{ background: theme.primaryDark }} />
              </div>
              <div className="theme-card-body">
                <div className="theme-card-name">
                  {theme.name || '(이름 없음)'}
                  <span className="mono">{String(theme.order).padStart(2, '0')}</span>
                </div>
                <div className="theme-card-meta">
                  {theme.unlockMethod === 'code' ? '코드 필요' : '무료'} ·{' '}
                  {theme.fontType === 'GOTHIC' ? '고딕' : 'PRETENDARD'}
                </div>
              </div>
            </Link>
          ))}
        </div>
      )}
    </div>
  )
}
