import { Navigate, NavLink, Route, Routes } from 'react-router-dom'
import { useAplikacija } from './Aplikacija.jsx'
import Dogodki from './strani/Dogodki.jsx'
import MojKoledar from './strani/MojKoledar.jsx'
import Lestvice from './strani/Lestvice.jsx'
import Formula1 from './strani/Formula1.jsx'
import Novice from './strani/Novice.jsx'
import Aktivnost from './strani/Aktivnost.jsx'
import Viri from './strani/Viri.jsx'

const STRANI = [
  ['/', 'Dogodki', Dogodki],
  ['/moj-koledar', 'Moj koledar', MojKoledar],
  ['/lestvice', 'Lestvice', Lestvice],
  ['/formula1', 'Formula 1', Formula1],
  ['/novice', 'Novice', Novice],
  ['/aktivnost', 'Slovenija', Aktivnost],
  ['/viri', 'Viri podatkov', Viri],
]

export default function App() {
  const { uporabniki, uporabnik, izberiUporabnika, povezan } = useAplikacija()
  return (
    <>
      <header className="glava">
        <div className="sirina">
          <NavLink to="/" className="znak"><img src="/favicon.svg" alt="" width="28" height="28" />SportSync</NavLink>
          <nav aria-label="Glavna navigacija">
            {STRANI.map(([pot, ime]) => <NavLink key={pot} to={pot} end={pot === '/'}>{ime}</NavLink>)}
          </nav>
          {uporabnik && (
            <label className="uporabnik">
              <span className="skrito">Uporabnik</span>
              <select value={uporabnik.id} onChange={e => izberiUporabnika(e.target.value)}>
                {uporabniki.map(u => <option key={u.id} value={u.id}>{u.ime}</option>)}
              </select>
            </label>
          )}
        </div>
      </header>
      {!povezan && <p className="izpad">Povezava z zaledjem ni vzpostavljena. Poskušam znova …</p>}
      <main className="sirina">
        <Routes>
          {STRANI.map(([pot, , Stran]) => <Route key={pot} path={pot} element={<Stran />} />)}
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
    </>
  )
}
