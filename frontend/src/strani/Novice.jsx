import { useState } from 'react'
import { SPORTI, datumCas, useApi } from '../api.js'
import { useAplikacija } from '../Aplikacija.jsx'
import { Izbira, Stanje } from '../deli/Skupno.jsx'

export default function Novice() {
  const { uporabnik, razlicica } = useAplikacija()
  const sporti = Object.entries(SPORTI).filter(([k]) => uporabnik.sporti.includes(k))
  const [sport, setSport] = useState('')
  const [iskanje, setIskanje] = useState('')
  const { podatki, napaka, nalaga } = useApi('/api/novice', razlicica.viri)
  const novice = (podatki ?? []).filter(n => (sport ? n.sport === sport : uporabnik.sporti.includes(n.sport))
    && (n.naslov + ' ' + n.opis).toLowerCase().includes(iskanje.trim().toLowerCase()))
  return (
    <>
      <div className="naslovna"><h1>Novice</h1></div>
      <div className="filtri">
        <input type="search" aria-label="Išči po novicah" placeholder="Išči po novicah" value={iskanje} onChange={e => setIskanje(e.target.value)} />
        {sporti.length > 1 && <Izbira oznaka="Šport" vrednost={sport} moznosti={[['', 'Vsi'], ...sporti]} ob={setSport} />}
      </div>
      <Stanje napaka={napaka} nalaga={nalaga} prazno={!novice.length && 'Ni novic, ki bi ustrezale iskanju.'}>
        <ul className="novice">
          {novice.map(n => (
            <li key={n.url} className={n.sport} lang="en">
              {n.slikaUrl && <img src={n.slikaUrl} alt="" loading="lazy" />}
              <div>
                <h2><a href={n.url} target="_blank" rel="noreferrer">{n.naslov}</a></h2>
                <p>{n.opis}</p>
                <p className="tiho" lang="sl">{SPORTI[n.sport]}, {datumCas(new Date(n.objavljeno))}</p>
              </div>
            </li>
          ))}
        </ul>
        <p className="tiho">Vir: BBC Sport</p>
      </Stanje>
    </>
  )
}
