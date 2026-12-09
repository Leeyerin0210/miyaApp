import { useEffect, useState } from 'react'
import { onAuthStateChanged, type User } from 'firebase/auth'
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'
import { auth } from './firebase'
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

  useEffect(() => {
    return onAuthStateChanged(auth, (u) => {
      setUser(u)
      setChecked(true)
    })
  }, [])

  if (!checked) return null
  if (!user) return <LoginPage />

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
