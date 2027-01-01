import { useEffect, useRef, useState } from 'react'
import { SPORTI, STATUSI, isoDan, klic, zacetek } from '../api.js'
import { useAplikacija } from '../Aplikacija.jsx'

const stevilo = v => (v === '' ? null : Number(v))

function zacetno(d, sport) {
  if (!d) {
    return { sport, naslov: '', tekmovanje: '', datum: isoDan(new Date()), ura: '18:00', prizorisce: '',
      status: 'SCHEDULED', domaciId: '', gostjeId: '', rezultatDomaci: '', rezultatGostje: '', zmagovalec: '' }
  }
  const z = zacetek(d)
  const [, a = '', b = ''] = /^(\d+) : (\d+)$/.exec(d.rezultat) ?? []
  return {
    sport: d.sport, naslov: d.domaci && d.gostje ? '' : d.naslov, tekmovanje: d.tekmovanje, datum: isoDan(z),
    ura: d.ura ? z.toTimeString().slice(0, 5) : '', prizorisce: d.prizorisce, status: d.status,
    domaciId: d.domaci?.id ?? '', gostjeId: d.gostje?.id ?? '', rezultatDomaci: a, rezultatGostje: b,
    zmagovalec: d.rezultat.startsWith('1. ') ? d.rezultat.slice(3) : '',
  }
}

/** Okno za dodajanje ali urejanje lastnega dogodka. Cas se vnasa lokalno in posilja v UTC. */
export default function ObrazecDogodka({ dogodek, ekipe, ob }) {
  const { uporabnik, sporoci, povecaj } = useAplikacija()
  const okno = useRef(null)
  const [v, setV] = useState(() => zacetno(dogodek, uporabnik.sporti[0]))
  const [napaka, setNapaka] = useState(null)
  const [brisanje, setBrisanje] = useState(false)
  const [dela, setDela] = useState(false)
  useEffect(() => { okno.current.showModal() }, [])

  const polje = ime => ({ name: ime, value: v[ime], onChange: e => setV(s => ({ ...s, [ime]: e.target.value })) })
  const ekipeSporta = ekipe.filter(e => e.sport === v.sport)

  async function izvedi(dejanje, sporocilo) {
    setDela(true)
    try {
      await dejanje()
      sporoci(sporocilo)
      povecaj('dogodki')
      ob()
    } catch (e) {
      setNapaka(e.message)
      setDela(false)
    }
  }

  function shrani(e) {
    e.preventDefault()
    const utc = v.ura ? new Date(`${v.datum}T${v.ura}`).toISOString() : null
    const telo = {
      ...v, datum: utc ? utc.slice(0, 10) : v.datum, ura: utc ? utc.slice(11, 16) : null,
      rezultatDomaci: stevilo(v.rezultatDomaci), rezultatGostje: stevilo(v.rezultatGostje),
    }
    izvedi(() => dogodek
      ? klic('/api/dogodki/' + encodeURIComponent(dogodek.id), { metoda: 'PUT', telo })
      : klic('/api/dogodki', { metoda: 'POST', telo }),
    dogodek ? 'Spremembe so shranjene.' : 'Dogodek je dodan.')
  }

  return (
    <dialog ref={okno} onClose={ob} aria-labelledby="naslov-okna">
      <form onSubmit={shrani} className="obrazec">
        <h2 id="naslov-okna">{dogodek ? 'Uredi dogodek' : 'Dodaj dogodek'}</h2>
        <label>Šport
          <select value={v.sport} onChange={e => setV(s => ({ ...s, sport: e.target.value, domaciId: '', gostjeId: '' }))}>
            {Object.entries(SPORTI).map(([k, ime]) => <option key={k} value={k}>{ime}</option>)}
          </select>
        </label>
        <label>Stanje
          <select {...polje('status')}>
            {Object.entries(STATUSI).map(([k, ime]) => <option key={k} value={k}>{ime}</option>)}
          </select>
        </label>
        {v.sport !== 'F1' && ['domaciId', 'gostjeId'].map((ime, i) => (
          <label key={ime}>{i ? 'Gostje' : 'Domači'}
            <select {...polje(ime)}>
              <option value="">Brez ekipe</option>
              {ekipeSporta.map(e => <option key={e.id} value={e.id}>{e.ime}</option>)}
            </select>
          </label>
        ))}
        <label className="celo">Naslov {v.domaciId && v.gostjeId && '(neobvezno)'}
          <input {...polje('naslov')} maxLength="200" required={!(v.domaciId && v.gostjeId)} />
        </label>
        <label>Datum<input type="date" {...polje('datum')} required /></label>
        <label>Ura<input type="time" {...polje('ura')} /></label>
        <label>Tekmovanje<input {...polje('tekmovanje')} maxLength="100" /></label>
        <label>Prizorišče<input {...polje('prizorisce')} maxLength="100" /></label>
        {v.status === 'FINISHED' && (v.sport === 'F1'
          ? <label className="celo">Zmagovalec<input {...polje('zmagovalec')} maxLength="100" /></label>
          : <>
              <label>Rezultat domači<input type="number" min="0" {...polje('rezultatDomaci')} /></label>
              <label>Rezultat gostje<input type="number" min="0" {...polje('rezultatGostje')} /></label>
            </>)}
        {napaka && <p className="napaka celo" role="alert">{napaka}</p>}
        <div className="gumbi celo">
          {dogodek && (brisanje
            ? <button type="button" className="nevarno" disabled={dela} onClick={() => izvedi(
                () => klic('/api/dogodki/' + encodeURIComponent(dogodek.id), { metoda: 'DELETE' }), 'Dogodek je izbrisan.')}>
                Res izbriši
              </button>
            : <button type="button" className="nevarno" onClick={() => setBrisanje(true)}>Izbriši</button>)}
          <span className="razmik" />
          <button type="button" onClick={() => okno.current.close()}>Prekliči</button>
          <button className="glavni" disabled={dela}>{dogodek ? 'Shrani spremembe' : 'Dodaj dogodek'}</button>
        </div>
      </form>
    </dialog>
  )
}
