import { useEffect, useRef } from 'react'
import { Link, Navigate, NavLink, Route, Routes } from 'react-router-dom'
import { useAplikacija } from './Aplikacija.jsx'
import Prijava from './strani/Prijava.jsx'
import Uvajanje from './strani/Uvajanje.jsx'
import Urnik from './strani/Urnik.jsx'
import Lestvice from './strani/Lestvice.jsx'
import Formula1 from './strani/Formula1.jsx'
import Novice from './strani/Novice.jsx'
import Aktivnost from './strani/Aktivnost.jsx'

const STRANI = [
  ['/', 'Moj urnik', Urnik],
  ['/lestvice', 'Lestvice', Lestvice],
  ['/formula1', 'Formula 1', Formula1],
  ['/novice', 'Novice', Novice],
  ['/slovenija', 'Slovenija', Aktivnost],
]

export default function App() {
  const { uporabnik, povezan, odjavi } = useAplikacija()
  const izpad = !povezan && <p className="izpad">Povezava z zaledjem ni vzpostavljena. Poskušam znova …</p>
  if (uporabnik === undefined) return izpad
  // nov racun brez izbranih sportov najprej opravi uvajanje
  if (!uporabnik?.sporti.length) {
    return (
      <>
        <header className="glava">
          <div className="sirina">
            <Znak />
            {uporabnik && <button className="odjava" onClick={odjavi}>Odjava</button>}
          </div>
        </header>
        {izpad}
        <main className="sirina">{uporabnik ? <Uvajanje key={uporabnik.id} racun={uporabnik} /> : <Prijava />}</main>
      </>
    )
  }
  const strani = STRANI.filter(([pot]) => pot !== '/formula1' || uporabnik.sporti.includes('F1'))
  return (
    <>
      <header className="glava">
        <div className="sirina">
          <NavLink to="/" className="znak"><Znak /></NavLink>
          <nav aria-label="Glavna navigacija">
            {strani.map(([pot, ime]) => <NavLink key={pot} to={pot} end={pot === '/'}>{ime}</NavLink>)}
          </nav>
          <Racun />
        </div>
      </header>
      {izpad}
      {/* key: ob prijavi z drugim racunom se filtri in izbire zacnejo znova */}
      <main className="sirina" key={uporabnik.id}>
        <Routes>
          {strani.map(([pot, , Stran]) => <Route key={pot} path={pot} element={<Stran />} />)}
          <Route path="/izbira" element={<Uvajanje racun={uporabnik} />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
    </>
  )
}

function Znak() {
  return <span className="znak"><img src="/favicon.svg" alt="" width="28" height="28" />SportSync</span>
}

/** Meni racuna: sprememba izbire in odjava. */
function Racun() {
  const { uporabnik, odjavi } = useAplikacija()
  const meni = useRef(null)
  const zapri = () => { meni.current.open = false }
  useEffect(() => {
    const obKliku = e => { if (meni.current && !meni.current.contains(e.target)) zapri() }
    const obTipki = e => { if (e.key === 'Escape' && meni.current?.open) { zapri(); meni.current.querySelector('summary').focus() } }
    document.addEventListener('click', obKliku)
    document.addEventListener('keydown', obTipki)
    return () => {
      document.removeEventListener('click', obKliku)
      document.removeEventListener('keydown', obTipki)
    }
  }, [])
  return (
    <details className="racun" ref={meni}>
      <summary>{uporabnik.ime}</summary>
      <div>
        <Link to="/izbira" onClick={zapri}>Uredi športe in ekipe</Link>
        <button onClick={odjavi}>Odjava</button>
      </div>
    </details>
  )
}
