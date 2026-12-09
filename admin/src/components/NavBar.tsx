import { useEffect, useState } from 'react'
import { NavLink } from 'react-router-dom'
import { signOut } from 'firebase/auth'
import { collection, onSnapshot } from 'firebase/firestore'
import { auth, db } from '../firebase'

const NAV = [
  { to: '/themes', label: '테마', collection: 'themes' },
  { to: '/voice-packs', label: '보이스팩', collection: 'voicePacks' },
  { to: '/schedules', label: '방송 스케줄', collection: 'schedules' },
  // 이 화면은 자기 컬렉션이 없다. 스케줄을 읽어 이미지를 만들 뿐이라 셀 것이 없다.
  { to: '/schedule-image', label: '스케줄표 이미지' },
  { to: '/ddays', label: 'D-Day', collection: 'ddays' },
  { to: '/notices', label: '공지', collection: 'notices' },
  // 문서가 하나뿐이라 셀 것이 없다.
  { to: '/releases', label: '앱 업데이트' },
  // 연동 상태·회원 수는 문서 하나·집계 쿼리라 사이드바에서 세지 않는다.
  { to: '/chzzk', label: '치지직 연동' },
  { to: '/members', label: '회원 권한' },
] as const satisfies readonly { to: string; label: string; collection?: string }[]

export function NavBar() {
  // 항목 수는 장식이 아니라 정보다 — 들어가기 전에 컬렉션 크기를 알 수 있게 한다.
  const [counts, setCounts] = useState<Record<string, number>>({})

  useEffect(() => {
    const unsubs = NAV.flatMap((item) =>
      'collection' in item
        ? [onSnapshot(collection(db, item.collection), (snap) => {
            setCounts((prev) => ({ ...prev, [item.collection]: snap.size }))
          })]
        : [],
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
            {'collection' in item && (
              <span className="nav-count">{counts[item.collection] ?? '·'}</span>
            )}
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
