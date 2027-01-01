import { useState } from 'react'
import { klic } from '../api.js'
import { useAplikacija } from '../Aplikacija.jsx'
import { Izbira } from '../deli/Skupno.jsx'

const NAJKRAJSE_GESLO = 8

export default function Prijava() {
  const { nastaviUporabnika } = useAplikacija()
  const [nov, setNov] = useState(false)
  const [ime, setIme] = useState('')
  const [geslo, setGeslo] = useState('')
  const [vidno, setVidno] = useState(false)
  const [napaka, setNapaka] = useState(null)
  const [dela, setDela] = useState(false)

  async function poslji(e) {
    e.preventDefault()
    setNapaka(null)
    setDela(true)
    try {
      nastaviUporabnika(await klic(nov ? '/api/racun' : '/api/racun/prijava', { metoda: 'POST', telo: { ime, geslo } }))
    } catch (err) {
      setNapaka(err.message)
      setDela(false)
    }
  }

  return (
    <div className="prijava">
      <h1>{nov ? 'Ustvarite račun' : 'Prijava'}</h1>
      <p>{nov ? 'Nato izberete športe in ekipe, ki jih spremljate.' : 'Vaš urnik tekem in dirk na enem mestu.'}</p>
      <Izbira oznaka="Prijava ali nov račun" vrednost={nov} moznosti={[[false, 'Prijava'], [true, 'Nov račun']]}
        ob={v => { setNov(v); setNapaka(null) }} />
      <form onSubmit={poslji}>
        <label>Uporabniško ime
          <input name="username" value={ime} maxLength="50" required autoComplete="username" autoCapitalize="none"
            onChange={e => setIme(e.target.value)} />
        </label>
        <label>Geslo {nov && <span className="tiho">vsaj {NAJKRAJSE_GESLO} znakov</span>}
          <input name="password" type={vidno ? 'text' : 'password'} value={geslo} required minLength={nov ? NAJKRAJSE_GESLO : undefined}
            autoComplete={nov ? 'new-password' : 'current-password'} onChange={e => setGeslo(e.target.value)} />
        </label>
        <label className="stikalo"><input type="checkbox" checked={vidno} onChange={e => setVidno(e.target.checked)} />Pokaži geslo</label>
        {napaka && <p className="napaka" role="alert">{napaka}</p>}
        <button className="glavni" disabled={dela}>{nov ? 'Ustvari račun' : 'Prijavi se'}</button>
      </form>
    </div>
  )
}
