import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { collection, onSnapshot, orderBy, query } from 'firebase/firestore'
import { db } from '../firebase'
import type { ThemeDoc } from './types'

export function ThemeListPage() {
  const [themes, setThemes] = useState<ThemeDoc[]>([])

  useEffect(() => {
    const q = query(collection(db, 'themes'), orderBy('order'))
    return onSnapshot(q, (snapshot) => {
      setThemes(snapshot.docs.map((d) => ({ id: d.id, ...d.data() } as ThemeDoc)))
    })
  }, [])

  return (
    <div>
      <h1>테마/목소리</h1>
      <Link to="/themes/new">+ 새 테마</Link>
      <div className="item-list">
        {themes.map((theme) => (
          <Link key={theme.id} to={`/themes/${theme.id}`} className="item-row">
            {theme.mainImage && <img src={theme.mainImage} alt="" />}
            <span style={{ width: 16, height: 16, background: theme.primary, borderRadius: 4 }} />
            <span>{theme.name}</span>
            <span style={{ color: '#888', fontSize: 12 }}>order {theme.order}</span>
          </Link>
        ))}
      </div>
    </div>
  )
}
