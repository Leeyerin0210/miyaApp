import { useEffect, useState } from 'react'
import { NavLink } from 'react-router-dom'
import { signOut } from 'firebase/auth'
import { collection, onSnapshot } from 'firebase/firestore'
import { auth, db } from '../firebase'

const NAV = [
  { to: '/themes', label: '테마 · 목소리', collection: 'themes' },
  { to: '/schedules', label: '방송 스케줄', collection: 'schedules' },
  { to: '/ddays', label: 'D-Day', collection: 'ddays' },
] as const

export function NavBar() {
  // 항목 수는 장식이 아니라 정보다 — 들어가기 전에 컬렉션 크기를 알 수 있게 한다.
  const [counts, setCounts] = useState<Record<string, number>>({})

  useEffect(() => {
    const unsubs = NAV.map((item) =>
      onSnapshot(collection(db, item.collection), (snap) => {
        setCounts((prev) => ({ ...prev, [item.collection]: snap.size }))
      }),
    )
    return () => unsubs.forEach((u) => u())
  }, [])

  return (
    <aside className="sidebar">
      <div className="sidebar-brand">
        <strong>MIYA</strong>
        <span>관리 콘솔</span>
      </div>
      <nav className="sidebar-nav">
        {NAV.map((item) => (
          <NavLink key={item.to} to={item.to}>
            {item.label}
            <span className="nav-count">{counts[item.collection] ?? '·'}</span>
          </NavLink>
        ))}
      </nav>
      <div className="sidebar-footer">
        <div className="sidebar-user">{auth.currentUser?.email}</div>
        <button className="btn btn--block btn--sm" onClick={() => signOut(auth)}>
          로그아웃
        </button>
      </div>
    </aside>
  )
}
