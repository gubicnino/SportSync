import { useEffect, useRef } from 'react'
import { Link, Navigate, NavLink, Route, Routes } from 'react-router-dom'
import { useAplikacija } from './Aplikacija.jsx'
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
  const { uporabniki, uporabnik, povezan } = useAplikacija()
  const izpad = !povezan && <p className="izpad">Povezava z zaledjem ni vzpostavljena. Poskušam znova …</p>
  if (!uporabniki) return izpad
  if (!uporabnik) {
    return (
      <>
        <header className="glava"><div className="sirina"><Znak /></div></header>
        {izpad}
        <main className="sirina"><Uvajanje /></main>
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
      {/* key: ob zamenjavi racuna se filtri in izbire zacnejo znova */}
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

/** Meni racuna: sprememba izbire, zamenjava racuna in nov racun. */
function Racun() {
  const { uporabniki, uporabnik, izberiUporabnika } = useAplikacija()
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
  const drugi = uporabniki.filter(u => u.id !== uporabnik.id)
  return (
    <details className="racun" ref={meni}>
      <summary>{uporabnik.ime}</summary>
      <div>
        <Link to="/izbira" onClick={zapri}>Uredi športe in ekipe</Link>
        {drugi.length > 0 && <p className="tiho">Zamenjaj račun</p>}
        {drugi.map(u => <button key={u.id} onClick={() => izberiUporabnika(u.id)}>{u.ime}</button>)}
        <button className="locen" onClick={() => izberiUporabnika(null)}>Nov račun</button>
      </div>
    </details>
  )
}
