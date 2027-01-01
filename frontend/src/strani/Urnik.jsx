import { useDeferredValue, useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { SPORTI, STATUSI, danMesec, datumCas, dolgDatum, dvaDela, isoDan, klic, parametri, plusDni, ponedeljek, sklon, useApi, zacetek } from '../api.js'
import { useAplikacija } from '../Aplikacija.jsx'
import { Izbira, Stanje, Vrstica } from '../deli/Skupno.jsx'
import ObrazecDogodka from '../deli/ObrazecDogodka.jsx'

const NA_STRAN = 100

/** Domaca stran: razpored vsega, kar uporabnik spremlja. */
export default function Urnik() {
  const { uporabnik, razlicica, sporoci, povecaj } = useAplikacija()
  const [obseg, setObseg] = useState('teden')
  const [teden, setTeden] = useState(() => ponedeljek(new Date()))
  const [dan, setDan] = useState(null) // null = cel teden
  const [sport, setSport] = useState('')
  const [ekipa, setEkipa] = useState('')
  const [status, setStatus] = useState('')
  const [iskanje, setIskanje] = useState('')
  const [prikazanih, setPrikazanih] = useState(NA_STRAN)
  const [urejan, setUrejan] = useState(undefined) // undefined = zaprto, null = nov dogodek
  const [tok, setTok] = useState(null)
  const povezava = useRef(null)
  const iskano = useDeferredValue(iskanje)

  const mojiSporti = Object.entries(SPORTI).filter(([k]) => uporabnik.sporti.includes(k))
  const ekipe = useApi('/api/grpc/ekipe', razlicica.dogodki)
  const mojeEkipe = (ekipe.podatki ?? []).filter(e => uporabnik.ekipe.includes(e.id) && (!sport || e.sport === sport))
    .sort((a, b) => a.ime.localeCompare(b.ime, 'sl'))
  const dnevi = useMemo(() => Array.from({ length: 7 }, (_, i) => plusDni(teden, i)), [teden])
  const poTednih = obseg === 'teden'
  // zaledje filtrira po datumu UTC, zato vzamemo dan vec na vsaki strani in obrezemo po lokalnem casu
  const filter = parametri({
    celiSporti: uporabnik.celiSporti.join(), ekipe: uporabnik.ekipe.join(), sport, ekipa, status, iskanje: iskano,
    od: poTednih ? isoDan(plusDni(teden, -1)) : '', do: poTednih ? isoDan(plusDni(teden, 7)) : '',
  })
  const { podatki, napaka, nalaga } = useApi('/api/grpc/dogodki?' + filter, razlicica.dogodki)

  const prihajajoci = useApi(`/api/uporabniki/${uporabnik.id}/dogodki`, razlicica.dogodki)
  const naslednji = prihajajoci.podatki?.find(d => zacetek(d) > plusDni(teden, 7))

  function ustaviTok() {
    povezava.current?.close()
    povezava.current = null
  }
  useEffect(() => () => ustaviTok(), [])
  // nov filter zakljuci predvajanje in vrne seznam na zacetek
  const [prejsnji, setPrejsnji] = useState(filter)
  if (prejsnji !== filter) {
    setPrejsnji(filter)
    setTok(null)
    setPrikazanih(NA_STRAN)
  }
  useEffect(() => ustaviTok, [filter])

  function predvajaj() {
    ustaviTok()
    setTok({ dogodki: [], tece: true })
    const vir = new EventSource(`/api/grpc/pretok?${filter}&zamikMs=120`)
    povezava.current = vir
    const koncaj = () => { vir.close(); setTok(t => t && { ...t, tece: false }) }
    vir.addEventListener('dogodek', e => {
      const d = JSON.parse(e.data)
      setTok(t => t && { ...t, dogodki: [...t.dogodki, d] })
    })
    vir.addEventListener('konec', koncaj)
    vir.addEventListener('napaka', koncaj)
    vir.onerror = koncaj
  }

  const vTednu = useMemo(() => {
    const vsi = tok?.dogodki ?? podatki?.dogodki ?? []
    if (!poTednih) return vsi
    const od = isoDan(dnevi[0])
    const doDne = isoDan(dnevi[6])
    return vsi.filter(d => { const k = isoDan(zacetek(d)); return k >= od && k <= doDne })
  }, [tok, podatki, poTednih, dnevi])

  const poDnevih = useMemo(() => {
    const m = new Map()
    for (const d of vTednu) {
      const k = isoDan(zacetek(d))
      if (!m.has(k)) m.set(k, [])
      m.get(k).push(d)
    }
    return m
  }, [vTednu])

  const izbrani = poTednih && dan ? poDnevih.get(dan) ?? [] : vTednu
  const skupine = new Map()
  for (const d of izbrani.slice(0, prikazanih)) {
    const k = isoDan(zacetek(d))
    skupine.set(k, [...(skupine.get(k) ?? []), d])
  }
  const najvec = Math.max(1, ...[...poDnevih.values()].map(x => x.length))

  async function uvozi(e) {
    const datoteka = e.target.files[0]
    e.target.value = ''
    if (!datoteka) return
    const telo = new FormData()
    telo.append('datoteka', datoteka)
    try {
      const { uvozenih } = await klic('/api/dogodki/uvoz', { metoda: 'POST', telo })
      sporoci(`Uvoženih dogodkov: ${uvozenih}.`)
      povecaj('dogodki')
    } catch (err) {
      sporoci(err.message, 'slabo')
    }
  }
  const premakni = n => { setTeden(t => plusDni(t, n * 7)); setDan(null) }
  const izvoz = oblika => '/api/dogodki/izvoz?' + parametri({
    oblika, uporabnik: uporabnik.id, sport, ekipa, status, iskanje,
    od: poTednih ? dan ?? isoDan(teden) : '', do: poTednih ? dan ?? isoDan(dnevi[6]) : '',
  })

  return (
    <>
      <div className="naslovna">
        <h1>Moj urnik</h1>
        <button className="glavni" onClick={() => setUrejan(null)}>Dodaj dogodek</button>
      </div>

      <div className="filtri">
        <input type="search" aria-label="Išči" placeholder="Ekipa, dirka ali prizorišče" value={iskanje} onChange={e => setIskanje(e.target.value)} />
        {mojiSporti.length > 1 && (
          <Izbira oznaka="Šport" vrednost={sport} moznosti={[['', 'Vsi'], ...mojiSporti]} ob={v => { setSport(v); setEkipa('') }} />
        )}
        {mojeEkipe.length > 1 && (
          <select aria-label="Ekipa" value={ekipa} onChange={e => setEkipa(e.target.value)}>
            <option value="">Vse moje ekipe</option>
            {mojeEkipe.map(e => <option key={e.id} value={e.id}>{e.ime}</option>)}
          </select>
        )}
        <select aria-label="Stanje" value={status} onChange={e => setStatus(e.target.value)}>
          <option value="">Vsa stanja</option>
          {Object.entries(STATUSI).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
        </select>
        <Izbira oznaka="Obdobje" vrednost={obseg} moznosti={[['teden', 'Teden'], ['vse', 'Cela sezona']]} ob={setObseg} />
      </div>

      <div className="dvojno siroko">
        <div>
          {poTednih && (
            <section className="trak" aria-label="Teden">
              <button aria-label="Prejšnji teden" onClick={() => premakni(-1)}>‹</button>
              {dnevi.map(d => {
                const k = isoDan(d)
                const seznam = poDnevih.get(k) ?? []
                return (
                  <button key={k} className={k === isoDan(new Date()) ? 'dan danes' : 'dan'} aria-pressed={dan === k}
                    aria-label={`${dolgDatum(d)}, dogodkov: ${seznam.length}`} onClick={() => setDan(dan === k ? null : k)}>
                    <span className="stolpec">
                      {Object.keys(SPORTI).map(s => {
                        const n = seznam.filter(x => x.sport === s).length
                        return n > 0 && <i key={s} className={s} title={`${SPORTI[s]}: ${n}`} style={{ height: `${n / najvec * 100}%` }} />
                      })}
                    </span>
                    <b>{danMesec(d)}</b>
                    <span>{dvaDela(d)}</span>
                  </button>
                )
              })}
              <button aria-label="Naslednji teden" onClick={() => premakni(1)}>›</button>
            </section>
          )}

          <div className="orodja">
            <span>{izbrani.length} {sklon(izbrani.length, 'dogodek', 'dogodka', 'dogodki', 'dogodkov')}</span>
            <ul className="legenda">{mojiSporti.map(([k, ime]) => <li key={k}><i className={k} />{ime}</li>)}</ul>
            {poTednih && dan && <button onClick={() => setDan(null)}>Cel teden</button>}
            {poTednih && <button onClick={() => { setTeden(ponedeljek(new Date())); setDan(isoDan(new Date())) }}>Danes</button>}
            {tok?.tece
              ? <button onClick={() => { ustaviTok(); setTok(null) }}>Ustavi predvajanje</button>
              : <button onClick={predvajaj} title="Dogodki prihajajo eden za drugim prek gRPC toka">Predvajaj razpored</button>}
          </div>

          <Stanje napaka={napaka} nalaga={nalaga}
            prazno={!izbrani.length && !tok?.tece && (
              <>
                {sport || ekipa || status || iskanje ? 'Za izbrane filtre ni dogodkov.' : poTednih ? `Ta ${dan ? 'dan' : 'teden'} ni dogodkov, ki jih spremljate.` : 'Dogodki se še prenašajo.'}
                {poTednih && naslednji && (
                  <> Naslednji je <button className="povezava" onClick={() => { setTeden(ponedeljek(zacetek(naslednji))); setDan(null) }}>
                    {naslednji.naslov}, {datumCas(zacetek(naslednji))}
                  </button></>
                )}
                {poTednih && prihajajoci.podatki?.length === 0 && (
                  <> Novi termini še niso objavljeni, pretekli dogodki so pod »Cela sezona«.
                    {uporabnik.sporti.includes('F1') && <> Datumi naslednjih dirk so na strani <Link to="/formula1">Formula 1</Link>.</>}</>
                )}
              </>
            )}>
            {[...skupine].map(([k, seznam]) => (
              <section key={k}>
                <h2 className="datum">{dolgDatum(new Date(k + 'T00:00'))}</h2>
                <ul className="razpored">
                  {seznam.map(d => (
                    <Vrstica key={d.id} d={d}>
                      {d.id.startsWith('rocno:') && <button onClick={() => setUrejan(d)}>Uredi</button>}
                    </Vrstica>
                  ))}
                </ul>
              </section>
            ))}
            {izbrani.length > prikazanih && (
              <button className="vec" onClick={() => setPrikazanih(n => n + NA_STRAN)}>Prikaži več ({izbrani.length - prikazanih})</button>
            )}
          </Stanje>
        </div>
        <StranskiStolpec izvoz={izvoz} uvozi={uvozi} />
      </div>

      {urejan !== undefined && <ObrazecDogodka dogodek={urejan} ekipe={ekipe.podatki ?? []} ob={() => setUrejan(undefined)} />}
    </>
  )
}

/** Obvestila, narocnina na koledar ter uvoz in izvoz. */
function StranskiStolpec({ izvoz, uvozi }) {
  const { uporabnik, razlicica, sporoci } = useAplikacija()
  const obvestila = useApi(`/api/obvestila?uporabnik=${uporabnik.id}`, razlicica.obvestila)
  const ics = `/calendar/${uporabnik.zeton}.ics`

  async function kopiraj() {
    try {
      await navigator.clipboard.writeText(location.origin + ics)
      sporoci('Naslov koledarja je kopiran.')
    } catch {
      sporoci('Kopiranje ni uspelo. Uporabite »Prenesi ICS«.', 'slabo')
    }
  }
  async function pocisti() {
    try {
      await klic('/api/obvestila?uporabnik=' + uporabnik.id, { metoda: 'DELETE' })
      obvestila.osvezi()
    } catch (e) {
      sporoci(e.message, 'slabo')
    }
  }
  return (
    <aside>
      <h2>Obvestila</h2>
      <Stanje napaka={obvestila.napaka} nalaga={obvestila.nalaga}
        prazno={!obvestila.podatki?.length && 'Ko se dogodek, ki ga spremljate, konča ali prestavi, se izpiše tukaj.'}>
        <ul className="obvestila">
          {obvestila.podatki?.slice(0, 8).map(o => (
            <li key={o.id}>{o.besedilo}<time>{datumCas(new Date(o.ustvarjeno))}</time></li>
          ))}
        </ul>
        <button onClick={pocisti}>Počisti obvestila</button>
      </Stanje>
      <h2>V vašem koledarju</h2>
      <p className="tiho">Naslov dodajte v svoj koledar in urnik se bo posodabljal sam.</p>
      <div className="vVrsti">
        <button onClick={kopiraj}>Kopiraj naslov</button>
        <a className="gumb" href={ics} download="sportsync.ics">Prenesi ICS</a>
      </div>
      <h2>Uvoz in izvoz</h2>
      <p className="tiho">Izvozijo se prikazani dogodki.</p>
      <div className="vVrsti">
        <a className="gumb" href={izvoz('json')}>Izvozi JSON</a>
        <a className="gumb" href={izvoz('xml')}>Izvozi XML</a>
        <label className="gumb">Uvozi XML<input type="file" accept=".xml" className="skrito" onChange={uvozi} /></label>
      </div>
    </aside>
  )
}
