import { useState } from 'react'
import { SPORTI, kratekDatum, useApi } from '../api.js'
import { useAplikacija } from '../Aplikacija.jsx'
import { Grb, Izbira, Stanje } from '../deli/Skupno.jsx'

const IZID = { Z: 'zmaga', R: 'remi', P: 'poraz' }
const dan = d => kratekDatum(new Date(d + 'T00:00'))

/** Najprej sport (samo izbrani), nato liga oziroma formula. */
export default function Lestvice() {
  const { uporabnik } = useAplikacija()
  const sporti = Object.keys(SPORTI).filter(s => uporabnik.sporti.includes(s))
  const [izbran, setSport] = useState(null)
  const sport = izbran ?? sporti[0]
  return (
    <>
      <div className="naslovna">
        <h1>Lestvice</h1>
        {sporti.length > 1 && (
          <Izbira oznaka="Šport" vrednost={sport} moznosti={sporti.map(s => [s, s === 'F1' ? 'Formula' : SPORTI[s]])} ob={setSport} />
        )}
      </div>
      {sport === 'F1' ? <Formule /> : <Lige key={sport} sport={sport} />}
    </>
  )
}

const tocke = x => Number(x.statistikaSezone?.['Season Points'] ?? 0)
/** Formula 1 iz zaledja v isto obliko, kot jo imata F2 in F3. */
const lestvicaF1 = (seznam, ime) => [...seznam].sort((a, b) => tocke(b) - tocke(a)).map((x, i) => ({
  mesto: i + 1, ime: ime(x), mostvo: x.mostvo, tocke: tocke(x),
  zmage: x.statistikaSezone?.['Grand Prix Wins'] ?? 0, stopnicke: x.statistikaSezone?.['Grand Prix Podiums'] ?? 0,
}))

function Formule() {
  const { razlicica } = useAplikacija()
  const [formula, setFormula] = useState('F1')
  const [pogled, setPogled] = useState('vozniki')
  const f1 = useApi('/api/f1', razlicica.viri)
  const f23 = useApi('/api/f2f3', razlicica.viri)
  const vir = formula === 'F1' ? f1 : f23
  const jeF1 = formula === 'F1'
  const vozniki = pogled === 'vozniki'
  const vrstice = (jeF1
    ? vozniki ? f1.podatki && lestvicaF1(f1.podatki.vozniki, v => `${v.ime} ${v.priimek}`) : f1.podatki && lestvicaF1(f1.podatki.mostva, m => m.ime)
    : f23.podatki?.[formula]?.[pogled]) ?? []
  const sezona = !jeF1 && f23.podatki?.[formula]?.sezona
  const najvec = Math.max(1, vrstice[0]?.tocke ?? 0)
  return (
    <>
      <div className="filtri">
        <Izbira oznaka="Formula" vrednost={formula} moznosti={[['F1', 'Formula 1'], ['F2', 'Formula 2'], ['F3', 'Formula 3']]} ob={setFormula} />
        <Izbira oznaka="Lestvica" vrednost={pogled} moznosti={[['vozniki', 'Vozniki'], ['mostva', 'Konstruktorji']]} ob={setPogled} />
      </div>
      <Stanje napaka={vir.napaka} nalaga={vir.nalaga} prazno={!vrstice.length && 'Lestvica se prvič prenaša. To lahko traja minuto ali dve.'}>
        {sezona && <p className="tiho">Sezona {sezona}</p>}
        <div className="drsi">
          <table>
            <thead>
              <tr>
                <th>#</th><th className="levo">{vozniki ? 'Voznik' : 'Konstruktor'}</th>{jeF1 && vozniki && <th className="levo">Moštvo</th>}
                {jeF1 && <><th>Zmage</th><th>Stopničke</th></>}<th className="levo sirok">Točke</th>
              </tr>
            </thead>
            <tbody>
              {vrstice.map(v => (
                <tr key={v.ime}>
                  <td>{v.mesto}</td><td className="levo"><b>{v.ime}</b></td>{jeF1 && vozniki && <td className="levo">{v.mostvo}</td>}
                  {jeF1 && <><td>{v.zmage}</td><td>{v.stopnicke}</td></>}
                  <td className="levo"><span className="crta"><i style={{ width: `${v.tocke / najvec * 100}%` }} /></span><b>{v.tocke}</b></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Stanje>
    </>
  )
}

function Lige({ sport }) {
  const { razlicica, uporabnik } = useAplikacija()
  const tekmovanja = useApi('/api/pipe/tekmovanja', razlicica.dogodki)
  const [izbrano, setIzbrano] = useState(null)
  const [ekipa, setEkipa] = useState(null)
  const lige = (tekmovanja.podatki ?? []).filter(t => t.sport === sport)
  // privzeto liga, v kateri igra katera od uporabnikovih ekip
  const ime = izbrano ?? (lige.find(t => t.ekipe.some(e => uporabnik.ekipe.includes(e.id))) ?? lige[0])?.ime
  const lestvica = useApi(ime && '/api/pipe/lestvica?tekmovanje=' + encodeURIComponent(ime), razlicica.dogodki)
  const ekipe = useApi('/api/grpc/ekipe', razlicica.dogodki)
  const grb = id => ekipe.podatki?.find(e => e.id === id)?.grbUrl
  const l = lestvica.podatki?.podatki
  const nogomet = l?.sport === 'FOOTBALL'

  return (
    <>
      {lige.length > 0 && (
        <div className="filtri">
          <Izbira oznaka="Liga" vrednost={ime} moznosti={lige.map(t => [t.ime, t.ime])} ob={v => { setIzbrano(v); setEkipa(null) }} />
        </div>
      )}
      <Stanje napaka={tekmovanja.napaka ?? lestvica.napaka} nalaga={tekmovanja.nalaga || lestvica.nalaga}
        prazno={!l && 'Tekme se še prenašajo.'}>
        {lestvica.podatki?.opozorilo && (
          <p className="izpad">Strežnik za statistiko ne odgovarja. Prikazana je zadnja izračunana lestvica.</p>
        )}
        {l && (
          <div className="dvojno siroko">
            <div className="drsi">
              <table>
                <thead>
                  <tr>
                    <th>#</th><th className="levo">Ekipa</th><th>Tekme</th><th>Zmage</th>{nogomet && <th>Remiji</th>}<th>Porazi</th>
                    <th>{nogomet ? 'Goli' : 'Koši na tekmo'}</th><th>Razlika</th><th>{nogomet ? 'Točke' : '% zmag'}</th><th>Zadnjih 5</th>
                  </tr>
                </thead>
                <tbody>
                  {l.vrstice.map(v => (
                    <tr key={v.ekipa.id} className={[ekipa === v.ekipa.id && 'izbrana', uporabnik.ekipe.includes(v.ekipa.id) && 'moja'].filter(Boolean).join(' ')}>
                      <td>{v.mesto}</td>
                      <td className="levo">
                        <button className="povezava" onClick={() => setEkipa(v.ekipa.id)}><Grb url={grb(v.ekipa.id)} />{v.ekipa.ime}</button>
                      </td>
                      <td>{v.odigrane}</td><td>{v.zmage}</td>{nogomet && <td>{v.remiji}</td>}<td>{v.porazi}</td>
                      <td>{nogomet ? `${v.dani}:${v.prejeti}` : `${v.povprecjeDani.toFixed(1)}:${v.povprecjePrejeti.toFixed(1)}`}</td>
                      <td>{v.razlika > 0 ? '+' : ''}{v.razlika}</td>
                      <td><b>{nogomet ? v.tocke : v.odstotekZmag.toFixed(1)}</b></td>
                      <td className="forma">{v.forma.map((f, i) => <i key={i} className={f} title={IZID[f]}>{f}</i>)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <aside>{ekipa ? <Statistika id={ekipa} grb={grb(ekipa)} /> : <Povzetek p={l.povzetek} />}</aside>
          </div>
        )}
      </Stanje>
    </>
  )
}

function Povzetek({ p }) {
  return (
    <>
      <h2>Sezona v številkah</h2>
      <dl>
        <dt>Odigrane tekme</dt><dd>{p.odigraneTekme}</dd>
        <dt>Povprečje na tekmo</dt><dd>{p.povprecjeNaTekmo}</dd>
        <dt>Zmage domačih</dt><dd>{p.odstotekZmagDomacih} %</dd>
        <dt>Zmage gostov</dt><dd>{p.odstotekZmagGostov} %</dd>
        {p.najvecjaZmaga && <><dt>Najvišja zmaga</dt><dd>{p.najvecjaZmaga.opis}</dd></>}
        {p.najvecTock && <><dt>Največ na eni tekmi</dt><dd>{p.najvecTock.opis}</dd></>}
      </dl>
      <p className="tiho">Izberite ekipo v lestvici za njeno statistiko.</p>
    </>
  )
}

function Statistika({ id, grb }) {
  const { podatki, napaka, nalaga } = useApi('/api/pipe/ekipe/' + encodeURIComponent(id))
  const s = podatki?.podatki
  return (
    <Stanje napaka={napaka} nalaga={nalaga || !s}>
      {s && (
        <>
          <h2><Grb url={grb} velikost={30} /> {s.ekipa.ime}</h2>
          <dl>
            <dt>Doma</dt><dd>{s.doma.zmage} zmag od {s.doma.odigrane}</dd>
            <dt>V gosteh</dt><dd>{s.gosti.zmage} zmag od {s.gosti.odigrane}</dd>
            <dt>Najdaljši niz zmag</dt><dd>{s.najdaljsiNizZmag}</dd>
            {s.brezPrejetegaZadetka != null && <><dt>Brez prejetega gola</dt><dd>{s.brezPrejetegaZadetka}</dd></>}
            {s.naslednjaTekma && <><dt>Naslednja tekma</dt><dd>{s.naslednjaTekma.nasprotnik}, {dan(s.naslednjaTekma.datum)}</dd></>}
          </dl>
          <h3>Zadnje tekme</h3>
          <ul className="obvestila">
            {s.zadnjeTekme.map(t => (
              <li key={t.tekmaId}>
                <span className="forma"><i className={t.izid} title={IZID[t.izid]}>{t.izid}</i></span> <b>{t.rezultat}</b> {t.doma ? 'proti' : 'pri'} {t.nasprotnik}
                <time>{dan(t.datum)}</time>
              </li>
            ))}
          </ul>
        </>
      )}
    </Stanje>
  )
}
