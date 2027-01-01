import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { SPORTI, klic, sklon, useApi } from '../api.js'
import { useAplikacija } from '../Aplikacija.jsx'
import { Grb } from '../deli/Skupno.jsx'

const OPISI = {
  FOOTBALL: 'Premier League, La Liga, Bundesliga, Serie A',
  F1: 'Treningi, kvalifikacije, sprinti in dirke',
  BASKETBALL: 'NBA',
}
const VPRASANJE = { FOOTBALL: 'Katere nogometne ekipe spremljate?', BASKETBALL: 'Katere košarkarske ekipe spremljate?' }

/**
 * Izbira v najvec treh korakih: sporti, nato ekipe za vsak izbran sport (F1 ekip nima).
 * Odpre se takoj po registraciji, pozneje pa sluzi za urejanje izbire.
 */
export default function Uvajanje({ racun }) {
  const { nastaviUporabnika, razlicica, sporoci } = useAplikacija()
  const pojdi = useNavigate()
  const [korak, setKorak] = useState(0)
  const prvic = !racun.sporti.length
  const [sporti, setSporti] = useState(racun.sporti)
  const [izbrane, setIzbrane] = useState(racun.ekipe)
  const [napaka, setNapaka] = useState(null)
  const [dela, setDela] = useState(false)
  const [brisanje, setBrisanje] = useState(false)
  const ekipe = useApi('/api/grpc/ekipe', razlicica.dogodki)
  const naslov = useRef(null)

  const koraki = [null, ...Object.keys(SPORTI).filter(s => s !== 'F1' && sporti.includes(s))]
  const sport = koraki[korak]
  const zadnji = korak === koraki.length - 1
  const preklopi = (seznam, v) => seznam.includes(v) ? seznam.filter(x => x !== v) : [...seznam, v]

  // ob novem koraku zacnemo na vrhu, bralnik zaslona pa prebere vprasanje
  useEffect(() => {
    if (korak > 0) naslov.current.focus()
    scrollTo(0, 0)
  }, [korak])

  async function naprej(e) {
    e.preventDefault()
    setNapaka(null)
    if (!sporti.length) return setNapaka('Izberite vsaj en šport.')
    if (!zadnji) return setKorak(korak + 1)
    setDela(true)
    try {
      nastaviUporabnika(await klic('/api/racun/izbira', { metoda: 'PUT', telo: { sporti, ekipe: izbrane } }))
      if (!prvic) sporoci('Izbira je shranjena.')
      pojdi('/')
    } catch (err) {
      setNapaka(err.message)
      setDela(false)
    }
  }

  async function izbrisi() {
    try {
      await klic('/api/racun', { metoda: 'DELETE' })
      pojdi('/')
      nastaviUporabnika(null)
    } catch (err) {
      setNapaka(err.message)
    }
  }

  const izbranihTu = (ekipe.podatki ?? []).filter(e => e.sport === sport && izbrane.includes(e.id)).length
  return (
    <form className="uvajanje" onSubmit={naprej}>
      {koraki.length > 1 && (
        <p className="napredek" aria-label={`Korak ${korak + 1} od ${koraki.length}`}>
          {koraki.map((k, i) => <i key={k ?? 'zacetek'} className={i <= korak ? 'ze' : undefined} />)}
        </p>
      )}
      {!sport ? (
        <>
          <h1 ref={naslov} tabIndex="-1">{prvic ? 'Kaj spremljate?' : 'Vaši športi in ekipe'}</h1>
          <p>{prvic ? `Pozdravljeni, ${racun.ime}. Izberite svoje športe in pripravili vam bomo urnik tekem in dirk.` : 'Urnik, lestvice in novice se prilagodijo izbiri.'}</p>
          <div className="sporti" role="group" aria-label="Športi">
            {Object.entries(SPORTI).map(([k, oznaka]) => (
              <button key={k} type="button" className={k} aria-pressed={sporti.includes(k)}
                onClick={() => { setSporti(s => preklopi(s, k)); setNapaka(null) }}>
                <b>{oznaka}</b><span>{OPISI[k]}</span>
              </button>
            ))}
          </div>
        </>
      ) : (
        <>
          <h1 ref={naslov} tabIndex="-1">{VPRASANJE[sport]}</h1>
          <p>Brez izbrane ekipe bo urnik pokazal vse tekme.</p>
          <IzbiraEkip key={sport} stanje={ekipe} ekipe={(ekipe.podatki ?? []).filter(e => e.sport === sport)}
            izbrane={izbrane} ob={id => setIzbrane(s => preklopi(s, id))} />
        </>
      )}
      {napaka && <p className="napaka" role="alert">{napaka}</p>}
      <div className="koncni">
        {korak > 0 && <button type="button" onClick={() => setKorak(korak - 1)}>Nazaj</button>}
        {!prvic && korak === 0 && <button type="button" onClick={() => pojdi('/')}>Prekliči</button>}
        <span className="razmik tiho" aria-live="polite">{sport && izbranihTu > 0 && `${izbranihTu} ${sklon(izbranihTu, 'ekipa', 'ekipi', 'ekipe', 'ekip')}`}</span>
        <button className="glavni" disabled={dela}>
          {!zadnji ? 'Naprej' : prvic ? 'Pokaži moj urnik' : 'Shrani izbiro'}
        </button>
      </div>
      {!prvic && korak === 0 && (
        <section className="obstojeci">
          {brisanje
            ? <button type="button" className="nevarno" onClick={izbrisi}>Res izbriši račun {racun.ime}</button>
            : <button type="button" className="nevarno" onClick={() => setBrisanje(true)}>Izbriši račun</button>}
        </section>
      )}
    </form>
  )
}

function IzbiraEkip({ stanje, ekipe, izbrane, ob }) {
  const [iskanje, setIskanje] = useState('')
  const iskano = poenostavi(iskanje.trim())
  const lige = Map.groupBy(ekipe.filter(e => poenostavi(e.ime).includes(iskano)), e => e.tekmovanje)
  if (stanje.napaka) return <p className="napaka" role="alert">{stanje.napaka}</p>
  if (!ekipe.length) {
    return <p className="prazno">Ekipe se še prenašajo in se bodo prikazale same. Lahko tudi nadaljujete in jih izberete pozneje.</p>
  }
  return (
    <>
      <input type="search" aria-label="Poišči ekipo" placeholder="Poišči ekipo" value={iskanje} onChange={e => setIskanje(e.target.value)}
        onKeyDown={e => { if (e.key === 'Enter') e.preventDefault() }} />
      {!lige.size && <p className="prazno">Nobena ekipa ne ustreza iskanju »{iskanje}«.</p>}
      {[...lige].map(([liga, seznam]) => (
        <section key={liga}>
          <h2>{liga}</h2>
          <div className="ekipe">
            {seznam.sort((a, b) => a.ime.localeCompare(b.ime, 'sl')).map(e => (
              <button key={e.id} type="button" aria-pressed={izbrane.includes(e.id)} onClick={() => ob(e.id)}>
                <Grb url={e.grbUrl} velikost={28} /><span>{e.ime}</span>
              </button>
            ))}
          </div>
        </section>
      ))}
    </>
  )
}

/** "Atlético" najdemo tudi z "atletico" */
const poenostavi = s => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
