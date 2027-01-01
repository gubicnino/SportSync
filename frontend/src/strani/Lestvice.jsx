import { useState } from 'react'
import { kratekDatum, useApi } from '../api.js'
import { useAplikacija } from '../Aplikacija.jsx'
import { Grb, Izbira, Stanje } from '../deli/Skupno.jsx'

const IZID = { Z: 'zmaga', R: 'remi', P: 'poraz' }
const dan = d => kratekDatum(new Date(d + 'T00:00'))

export default function Lestvice() {
  const { razlicica } = useAplikacija()
  const tekmovanja = useApi('/api/pipe/tekmovanja', razlicica.dogodki)
  const [izbrano, setIzbrano] = useState(null)
  const [ekipa, setEkipa] = useState(null)
  const ime = izbrano ?? tekmovanja.podatki?.[0]?.ime
  const lestvica = useApi(ime && '/api/pipe/lestvica?tekmovanje=' + encodeURIComponent(ime), razlicica.dogodki)
  const ekipe = useApi('/api/grpc/ekipe', razlicica.dogodki)
  const grb = id => ekipe.podatki?.find(e => e.id === id)?.grbUrl
  const l = lestvica.podatki?.podatki
  const nogomet = l?.sport === 'FOOTBALL'

  return (
    <>
      <div className="naslovna">
        <h1>Lestvice</h1>
        {ime && <Izbira oznaka="Tekmovanje" vrednost={ime} moznosti={tekmovanja.podatki.map(t => [t.ime, t.ime])}
          ob={v => { setIzbrano(v); setEkipa(null) }} />}
      </div>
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
                    <tr key={v.ekipa.id} className={ekipa === v.ekipa.id ? 'izbrana' : undefined}>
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
