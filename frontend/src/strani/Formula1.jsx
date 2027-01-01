import { useState } from 'react'
import { isoDan, klic, useApi, zacetek } from '../api.js'
import { useAplikacija } from '../Aplikacija.jsx'
import { Izbira, Stanje } from '../deli/Skupno.jsx'

const SEJE = [
  ['TRENING_1', 'Trening 1'], ['TRENING_2', 'Trening 2'], ['TRENING_3', 'Trening 3'],
  ['SPRINT_KVALIFIKACIJE', 'Sprint kvalifikacije'], ['SPRINT', 'Sprint'], ['KVALIFIKACIJE', 'Kvalifikacije'], ['DIRKA', 'Dirka'],
]
const tocke = x => Number(x.statistikaSezone?.['Season Points'] ?? 0)
const poTockah = seznam => [...seznam].sort((a, b) => tocke(b) - tocke(a))

export default function Formula1() {
  const { razlicica } = useAplikacija()
  const [pogled, setPogled] = useState('vozniki')
  const f1 = useApi('/api/f1', razlicica.viri)
  const d = f1.podatki
  return (
    <>
      <div className="naslovna">
        <h1>Formula 1</h1>
        <Izbira oznaka="Pogled" vrednost={pogled} ob={setPogled}
          moznosti={[['vozniki', 'Vozniki'], ['mostva', 'Moštva'], ['proge', 'Proge'], ['vodic', 'AI vodič']]} />
      </div>
      {pogled === 'vodic' ? <Vodic /> : (
        <Stanje napaka={f1.napaka} nalaga={f1.nalaga}
          prazno={!d?.vozniki.length && 'Podatki se prvič prenašajo s formula1.com. To traja približno minuto.'}>
          {d && pogled === 'vozniki' && <Vozniki vozniki={poTockah(d.vozniki)} />}
          {d && pogled === 'mostva' && <Mostva mostva={poTockah(d.mostva)} vozniki={d.vozniki} />}
          {d && pogled === 'proge' && <Proge proge={d.proge} sezona={d.sezonaProg} />}
        </Stanje>
      )}
    </>
  )
}

function Vozniki({ vozniki }) {
  const najvec = Math.max(1, tocke(vozniki[0]))
  return (
    <div className="drsi">
      <table>
        <thead><tr><th>#</th><th className="levo">Voznik</th><th className="levo">Moštvo</th><th>Zmage</th><th>Stopničke</th><th className="levo sirok">Točke</th></tr></thead>
        <tbody>
          {vozniki.map((v, i) => (
            <tr key={v.id}>
              <td>{i + 1}</td>
              <td className="levo"><a href={v.url} target="_blank" rel="noreferrer">{v.ime} <b>{v.priimek}</b></a> <span className="tiho">{v.stevilka}</span></td>
              <td className="levo">{v.mostvo}</td>
              <td>{v.statistikaSezone?.['Grand Prix Wins'] ?? 0}</td>
              <td>{v.statistikaSezone?.['Grand Prix Podiums'] ?? 0}</td>
              <td className="levo"><span className="crta"><i style={{ width: `${tocke(v) / najvec * 100}%` }} /></span><b>{tocke(v)}</b></td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

function Mostva({ mostva, vozniki }) {
  const ime = id => { const v = vozniki.find(x => x.id === id); return v ? `${v.ime} ${v.priimek}` : id }
  return (
    <ul className="mostva">
      {mostva.map(m => (
        <li key={m.id}>
          {m.dirkalnikUrl && <img src={m.dirkalnikUrl} alt={`Dirkalnik ${m.ime}`} loading="lazy" />}
          <h2>{m.ime} <b>{tocke(m)} točk</b></h2>
          <p>{m.vozniki?.map(ime).join(' in ')}</p>
          <p className="tiho">{[m.sefEkipe && `vodja ${m.sefEkipe}`, m.pogonskaEnota && `motor ${m.pogonskaEnota}`].filter(Boolean).join(', ')}</p>
        </li>
      ))}
    </ul>
  )
}

function Proge({ proge, sezona }) {
  return (
    <>
      <p className="tiho">Sezona {sezona}</p>
      <div className="drsi">
        <table>
          <thead><tr><th>Krog</th><th className="levo">Proga</th><th className="levo">Termin</th><th>Dolžina</th><th>Krogov</th><th className="levo">Rekord kroga</th></tr></thead>
          <tbody>
            {proge.map(p => (
              <tr key={p.id}>
                <td>{p.krog}</td><td className="levo"><a href={p.url} target="_blank" rel="noreferrer">{p.drzava}</a> <span className="tiho">{p.kraj}</span></td>
                <td className="levo">{p.termin}</td><td>{p.dolzinaKm && `${p.dolzinaKm.toLocaleString('sl-SI')} km`}</td><td>{p.steviloKrogov}</td>
                <td className="levo">{p.rekordKroga && `${p.rekordKroga}, ${p.rekordVoznik} (${p.rekordLeto})`}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  )
}

/** LLM prek OpenRouterja: dejstva so iz koledarja, model doda pomembnost, komentar in nasvet. */
function Vodic() {
  const koledar = useApi('/api/grpc/dogodki?sport=F1')
  const [rocniDatum, setDatum] = useState('')
  const [ekipa, setEkipa] = useState('')
  const [okno, setOkno] = useState(7)
  const [seje, setSeje] = useState(['KVALIFIKACIJE', 'SPRINT', 'DIRKA'])
  const [opomba, setOpomba] = useState('')
  const [stanje, setStanje] = useState({})
  const [zdaj] = useState(() => Date.now())

  // privzeto dirkaski vikend, ki je najblizje danasnjemu dnevu
  const najblizja = koledar.podatki?.dogodki.filter(d => d.tip === 'F1_RACE')
    .sort((a, b) => Math.abs(zacetek(a) - zdaj) - Math.abs(zacetek(b) - zdaj))[0]
  const datum = rocniDatum || (najblizja ? isoDan(zacetek(najblizja)) : '')
  const ekipe = useApi(datum && `/api/llm/f1/ekipe?sezona=${datum.slice(0, 4)}`)
  const izbranaEkipa = ekipe.podatki?.some(e => e.id === ekipa) ? ekipa : ekipe.podatki?.[0]?.id ?? ''

  async function poslji(e) {
    e.preventDefault()
    setStanje({ dela: true })
    try {
      const odgovor = await klic('/api/llm/f1/spored', { metoda: 'POST', telo: {
        ekipaId: izbranaEkipa, datum, okno, seje, opomba, casovniPas: Intl.DateTimeFormat().resolvedOptions().timeZone,
      } })
      setStanje({ odgovor })
    } catch (err) {
      setStanje({ napaka: err.message })
    }
  }
  const o = stanje.odgovor
  return (
    <div className="dvojno obratno">
      <form className="obrazec" onSubmit={poslji}>
        <label className="celo">Navijam za
          <select value={izbranaEkipa} onChange={e => setEkipa(e.target.value)}>
            {ekipe.podatki?.map(e => <option key={e.id} value={e.id}>{e.ime}</option>)}
          </select>
        </label>
        <label>Okoli datuma<input type="date" value={datum} required onChange={e => setDatum(e.target.value)} /></label>
        <label>Obdobje
          <select value={okno} onChange={e => setOkno(Number(e.target.value))}>
            {[3, 7, 14].map(n => <option key={n} value={n}>± {n} dni</option>)}
          </select>
        </label>
        <fieldset className="celo"><legend>Seje</legend>
          {SEJE.map(([k, ime]) => (
            <label key={k} className="stikalo"><input type="checkbox" checked={seje.includes(k)}
              onChange={() => setSeje(s => s.includes(k) ? s.filter(x => x !== k) : [...s, k])} />{ime}</label>
          ))}
        </fieldset>
        <label className="celo">Kaj vas zanima?
          <textarea rows="3" maxLength="200" value={opomba} onChange={e => setOpomba(e.target.value)} placeholder="Npr. sem nov gledalec Formule 1" />
        </label>
        <button className="glavni celo" disabled={stanje.dela || !izbranaEkipa || !seje.length}>{stanje.dela ? 'Pripravljam …' : 'Pripravi vodič'}</button>
        {ekipe.napaka && <p className="napaka celo">{ekipe.napaka}</p>}
        {ekipe.podatki?.length === 0 && <p className="tiho celo">Za to sezono ekipe še niso objavljene. Izberite drug datum.</p>}
      </form>
      <div>
        {stanje.napaka && <p className="napaka" role="alert">{stanje.napaka}</p>}
        {stanje.dela && <p className="tiho">Jezikovni model piše komentarje. To lahko traja do minute.</p>}
        {!o && !stanje.dela && !stanje.napaka && <p className="prazno">Izberite ekipo in obdobje. Jezikovni model bo ocenil, katere seje so vredne ogleda.</p>}
        {o && (
          <>
            <p className="povzetek">{o.povzetek}</p>
            <ul className="vodic">
              {o.dogodki.map(d => (
                <li key={d.id}>
                  <h3>{d.dirka}, {d.seja.toLowerCase()}</h3>
                  <p className="tiho">{d.zacetekLokalno}{d.pomembnost && `, pomembnost ${d.pomembnost} od 5`}</p>
                  {d.rezultat && <p><b>{d.rezultat}</b></p>}
                  <p>{d.komentar}</p>
                  {d.nasvet && <p>Nasvet: {d.nasvet}</p>}
                </li>
              ))}
            </ul>
            {o.model && <p className="tiho">Besedilo je napisal model {o.model} in lahko vsebuje napake.</p>}
          </>
        )}
      </div>
    </div>
  )
}
