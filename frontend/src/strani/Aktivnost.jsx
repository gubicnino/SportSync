import { useState } from 'react'
import { kratekDatum, parametri, useApi } from '../api.js'
import { Stanje } from '../deli/Skupno.jsx'

const ime = o => (o === 'SKUPAJ' ? 'Vsi' : o)

function Stolpci({ naslov, vrstice }) {
  return (
    <section>
      <h2>{naslov}</h2>
      <ul className="stolpci">
        {vrstice.map(([oznaka, v]) => (
          <li key={oznaka}>
            <span>{oznaka}</span>
            <span className="crta"><i style={{ width: `${v ?? 0}%` }} /></span>
            <b>{v == null ? 'ni podatka' : `${v} %`}</b>
          </li>
        ))}
      </ul>
    </section>
  )
}

export default function Aktivnost() {
  const [leto, setLeto] = useState('')
  const [spol, setSpol] = useState('')
  const [starost, setStarost] = useState('')
  const a = useApi('/api/opendata/sport-activity?' + parametri({ leto, spol, starost }))
  const b = useApi('/api/opendata/sport-activity/po-starosti?' + parametri({ leto, spol }))
  const p = a.podatki
  return (
    <>
      <div className="naslovna"><h1>Kako pogosto se gibljemo v Sloveniji</h1></div>
      {p && (
        <div className="filtri">
          {[['Leto', 'leto', setLeto], ['Spol', 'spol', setSpol], ['Starost', 'starost', setStarost]].map(([oznaka, kljuc, nastavi]) => (
            <label key={kljuc} className="vVrsti">{oznaka}
              <select value={p.izbrano[kljuc === 'starost' ? 'starostnaSkupina' : kljuc].koda} onChange={e => nastavi(e.target.value)}>
                {p.filtri[kljuc].map(k => <option key={k.koda} value={k.koda}>{ime(k.oznaka)}</option>)}
              </select>
            </label>
          ))}
        </div>
      )}
      <Stanje napaka={a.napaka ?? b.napaka} nalaga={!p || !b.podatki}>
        {p && b.podatki && (
          <>
            <p className="povzetek">{p.aktivniVsajEnkratTedensko} % izbrane skupine je športno aktivnih vsaj enkrat na teden.</p>
            <div className="grafa">
              <Stolpci naslov="Pogostost športne aktivnosti" vrstice={p.podatki.map(x => [x.pogostost, x.delez])} />
              <Stolpci naslov="Aktivni vsaj enkrat na teden po starosti"
                vrstice={b.podatki.podatki.map(x => [x.starostnaSkupina, x.aktivniVsajEnkratTedensko])} />
            </div>
            <p className="tiho">
              Vir: <a href={p.vir.url} target="_blank" rel="noreferrer">{p.vir.izvor}</a>, {p.vir.licenca}
              {p.vir.posodobljeno && `, posodobljeno ${kratekDatum(new Date(p.vir.posodobljeno))}`}
            </p>
          </>
        )}
      </Stanje>
    </>
  )
}
