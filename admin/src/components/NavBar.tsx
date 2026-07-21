import { NavLink } from 'react-router-dom'
import { signOut } from 'firebase/auth'
import { auth } from '../firebase'

export function NavBar() {
  return (
    <nav className="navbar">
      <NavLink to="/themes">테마/목소리</NavLink>
      <NavLink to="/schedules">스케줄</NavLink>
      <NavLink to="/ddays">D-Day</NavLink>
      <button onClick={() => signOut(auth)}>로그아웃</button>
    </nav>
  )
}
