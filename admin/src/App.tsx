import { useEffect, useState } from 'react'
import { deleteUser, onAuthStateChanged, signOut, type User } from 'firebase/auth'
import { doc, getDoc } from 'firebase/firestore'
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'
import { auth, db } from './firebase'
import { adminAccess, NOT_ADMIN_MESSAGE } from './auth/adminAccess'
import { LoginPage } from './auth/LoginPage'
import { NavBar } from './components/NavBar'
import { ThemeListPage } from './themes/ThemeListPage'
import { ThemeEditPage } from './themes/ThemeEditPage'
import { VoicePackListPage } from './voicepacks/VoicePackListPage'
import { VoicePackEditPage } from './voicepacks/VoicePackEditPage'
import { SchedulesPage } from './schedules/SchedulesPage'
import { ScheduleImagePage } from './schedule-image/ScheduleImagePage'
import { DDaysPage } from './ddays/DDaysPage'
import { NoticesPage } from './notices/NoticesPage'
import { ReleasesPage } from './releases/ReleasesPage'
import { ChzzkPage } from './chzzk/ChzzkPage'
import { MembersPage } from './chzzk/MembersPage'
import './App.css'

export default function App() {
  const [user, setUser] = useState<User | null>(null)
  const [checked, setChecked] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    return onAuthStateChanged(auth, async (u) => {
      if (!u) {
        setUser(null)
        setChecked(true)
        return
      }
      // 관리자인지 확인한 뒤에야 콘솔을 연다. admins/{uid}는 본인만 읽을 수 있다.
      const isAdmin = await getDoc(doc(db, 'admins', u.uid)).then((s) => s.exists(), () => false)
      const access = adminAccess({ isAdmin, providers: u.providerData.map((p) => p.providerId) })
      if (access === 'allow') {
        setNotice(null)
        setUser(u)
        setChecked(true)
        return
      }
      setNotice(NOT_ADMIN_MESSAGE)
      // 지우기가 실패해도(드묾) 로그아웃은 한다. 그 계정은 콘솔에서 지운다.
      if (access === 'delete') await deleteUser(u).catch(() => signOut(auth))
      else await signOut(auth)
    })
  }, [])

  if (!checked) return null
  if (!user) return <LoginPage notice={notice} />

  return (
    <BrowserRouter>
      <div className="app-shell">
        <NavBar />
        <main className="page-content">
          <Routes>
            <Route path="/" element={<Navigate to="/themes" replace />} />
            <Route path="/themes" element={<ThemeListPage />} />
            <Route path="/themes/:themeId" element={<ThemeEditPage />} />
            <Route path="/themes/new" element={<ThemeEditPage />} />
            <Route path="/voice-packs" element={<VoicePackListPage />} />
            <Route path="/voice-packs/:packId" element={<VoicePackEditPage />} />
            <Route path="/voice-packs/new" element={<VoicePackEditPage />} />
            <Route path="/schedules" element={<SchedulesPage />} />
            <Route path="/schedule-image" element={<ScheduleImagePage />} />
            <Route path="/ddays" element={<DDaysPage />} />
            <Route path="/notices" element={<NoticesPage />} />
            <Route path="/releases" element={<ReleasesPage />} />
            <Route path="/chzzk" element={<ChzzkPage />} />
            <Route path="/members" element={<MembersPage />} />
          </Routes>
        </main>
      </div>
    </BrowserRouter>
  )
}
