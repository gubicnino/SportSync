import { useState } from 'react'
import { datumCas, dolgDatum, isoDan, klic, useApi, zacetek } from '../api.js'
import { useAplikacija } from '../Aplikacija.jsx'
import { Grb, Stanje, Vrstica } from '../deli/Skupno.jsx'

export default function MojKoledar() {
  const { uporabnik } = useAplikacija()
  return (
    <>
      <div className="naslovna">
        <h1>Moj koledar</h1>
        <NovUporabnik />
      </div>
      {uporabnik
        ? <Koledar key={uporabnik.id} u={uporabnik} />
        : <p className="prazno">Uporabnikov še ni. Dodajte prvega ali počakajte, da se prenesejo ekipe.</p>}
    </>
  )
}

function NovUporabnik() {
  const { osveziUporabnike, izberiUporabnika, sporoci } = useAplikacija()
  const [ime, setIme] = useState('')
  async function dodaj(e) {
    e.preventDefault()
    try {
      const u = await klic('/api/uporabniki', { metoda: 'POST', telo: { ime, f1: false, ekipe: [] } })
      setIme('')
      osveziUporabnike()
      izberiUporabnika(u.id)
    } catch (err) {
      sporoci(err.message, 'slabo')
    }
  }
  return (
    <form className="vVrsti" onSubmit={dodaj}>
      <input aria-label="Ime novega uporabnika" placeholder="Ime" value={ime} maxLength="50" required onChange={e => setIme(e.target.value)} />
      <button>Dodaj uporabnika</button>
    </form>
  )
}

function Koledar({ u }) {
  const { razlicica, osveziUporabnike, sporoci } = useAplikacija()
  const [shranjeno, setShranjeno] = useState(0)
  const [brisanje, setBrisanje] = useState(false)
  const ekipe = useApi('/api/grpc/ekipe', razlicica.dogodki)
  const dogodki = useApi(`/api/uporabniki/${u.id}/dogodki`, razlicica.dogodki + shranjeno)
  const obvestila = useApi(`/api/obvestila?uporabnik=${u.id}`, razlicica.obvestila)
  const [iskanje, setIskanje] = useState('')
  const ics = `${location.origin}/calendar/${u.zeton}.ics`

  async function spremeni(sprememba) {
    try {
      await klic('/api/uporabniki/' + u.id, { metoda: 'PUT', telo: { ime: u.ime, f1: u.f1, ekipe: u.ekipe, ...sprememba } })
      osveziUporabnike()
      setShranjeno(n => n + 1)
    } catch (e) {
      sporoci(e.message, 'slabo')
    }
  }
  const preklopi = id => spremeni({ ekipe: u.ekipe.includes(id) ? u.ekipe.filter(x => x !== id) : [...u.ekipe, id] })

  async function kopiraj() {
    try {
      await navigator.clipboard.writeText(ics)
      sporoci('Naslov koledarja je kopiran.')
    } catch {
      sporoci('Kopiranje ni uspelo. Označite naslov in ga kopirajte ročno.', 'slabo')
    }
  }
  async function izbrisi() {
    try {
      await klic('/api/uporabniki/' + u.id, { metoda: 'DELETE' })
      osveziUporabnike()
    } catch (e) {
      sporoci(e.message, 'slabo')
    }
  }
  async function pocisti() {
    try {
      await klic('/api/obvestila?uporabnik=' + u.id, { metoda: 'DELETE' })
      obvestila.osvezi()
    } catch (e) {
      sporoci(e.message, 'slabo')
    }
  }

  const lige = Map.groupBy((ekipe.podatki ?? [])
    .filter(e => e.ime.toLowerCase().includes(iskanje.toLowerCase()))
    .sort((a, b) => a.ime.localeCompare(b.ime, 'sl')), e => e.tekmovanje)
  const poDnevih = Map.groupBy(dogodki.podatki ?? [], d => isoDan(zacetek(d)))

  return (
    <div className="dvojno">
      <div>
        <section className="narocnina">
          <h2>Naročite se v svojem koledarju</h2>
          <p>Naslov dodajte v Google, Apple ali Outlook koledar in dogodki se bodo posodabljali sami.</p>
          <div className="vVrsti">
            <input readOnly aria-label="Naslov koledarja ICS" value={ics} onFocus={e => e.target.select()} />
            <button className="glavni" onClick={kopiraj}>Kopiraj naslov</button>
            <a className="gumb" href={`/calendar/${u.zeton}.ics`} download="sportsync.ics">Prenesi ICS</a>
          </div>
        </section>
        <h2>Prihajajoči dogodki</h2>
        <Stanje napaka={dogodki.napaka} nalaga={dogodki.nalaga}
          prazno={!dogodki.podatki?.length && 'Ni prihajajočih dogodkov. Na desni izberite ekipe, ki jih spremljate.'}>
          {[...poDnevih].map(([k, seznam]) => (
            <section key={k}>
              <h3 className="datum">{dolgDatum(new Date(k + 'T00:00'))}</h3>
              <ul className="razpored">{seznam.map(d => <Vrstica key={d.id} d={d} />)}</ul>
            </section>
          ))}
        </Stanje>
      </div>
      <aside>
        <h2>Obvestila</h2>
        <Stanje napaka={obvestila.napaka} nalaga={obvestila.nalaga}
          prazno={!obvestila.podatki?.length && 'Ko se dogodek, ki ga spremljate, konča ali prestavi, se izpiše tukaj.'}>
          <ul className="obvestila">
            {obvestila.podatki?.slice(0, 10).map(o => (
              <li key={o.id}>{o.besedilo}<time>{datumCas(new Date(o.ustvarjeno))}</time></li>
            ))}
          </ul>
          <button onClick={pocisti}>Počisti obvestila</button>
        </Stanje>

        <h2>Spremljam</h2>
        <label className="stikalo F1"><input type="checkbox" checked={u.f1} onChange={e => spremeni({ f1: e.target.checked })} />Formula 1, vse seje</label>
        <input type="search" aria-label="Poišči ekipo" placeholder="Poišči ekipo" value={iskanje} onChange={e => setIskanje(e.target.value)} />
        {ekipe.napaka && <p className="napaka">{ekipe.napaka}</p>}
        {[...lige].map(([liga, seznam]) => (
          <details key={liga} open={Boolean(iskanje) || undefined}>
            <summary>{liga} <span className="tiho">{seznam.filter(e => u.ekipe.includes(e.id)).length} od {seznam.length}</span></summary>
            {seznam.map(e => (
              <label key={e.id} className="stikalo">
                <input type="checkbox" checked={u.ekipe.includes(e.id)} onChange={() => preklopi(e.id)} /><Grb url={e.grbUrl} />{e.ime}
              </label>
            ))}
          </details>
        ))}
        <p>
          {brisanje
            ? <button className="nevarno" onClick={izbrisi}>Res izbriši uporabnika {u.ime}</button>
            : <button className="nevarno" onClick={() => setBrisanje(true)}>Izbriši uporabnika</button>}
        </p>
      </aside>
    </div>
  )
}
