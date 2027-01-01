import { useCallback, useEffect, useState } from 'react'

/** Klic zaledja; ob napaki vrze Error s sporocilom iz polja "napaka". */
export async function klic(pot, { metoda = 'GET', telo } = {}) {
  const datoteka = telo instanceof FormData
  let odgovor
  try {
    odgovor = await fetch(pot, {
      method: metoda,
      headers: telo && !datoteka ? { 'Content-Type': 'application/json' } : undefined,
      body: datoteka ? telo : telo && JSON.stringify(telo),
    })
  } catch {
    throw new Error('Zaledje ni dosegljivo. Preverite, ali teče na vratih 8080.')
  }
  const besedilo = await odgovor.text()
  let vsebina = null
  try {
    vsebina = besedilo ? JSON.parse(besedilo) : null
  } catch {
    // odgovor ni JSON (npr. proxy, ko zaledje ne tece)
  }
  if (!odgovor.ok) {
    // seja je potekla: Aplikacija preveri prijavo in pokaze prijavno stran
    if (odgovor.status === 401 && !pot.startsWith('/api/racun/prijava')) dispatchEvent(new Event('niprijave'))
    throw new Error(vsebina?.napaka ?? (odgovor.status >= 500
      ? 'Zaledje ni dosegljivo ali je prišlo do napake (HTTP ' + odgovor.status + ').'
      : 'Zahtevek ni uspel (HTTP ' + odgovor.status + ').'))
  }
  return vsebina
}

/** Prebere podatke ob spremembi poti ali "razlicice" (ta se poveca, ko zaledje javi spremembo). */
export function useApi(pot, razlicica = 0) {
  const [stanje, setStanje] = useState({ podatki: null, napaka: null, pot: null })
  const [rocno, setRocno] = useState(0)
  useEffect(() => {
    if (!pot) return
    let veljaven = true
    klic(pot).then(
      podatki => veljaven && setStanje({ podatki, napaka: null, pot }),
      e => veljaven && setStanje(s => ({ podatki: s.pot === pot ? s.podatki : null, napaka: e.message, pot })),
    )
    return () => { veljaven = false }
  }, [pot, razlicica, rocno])
  const osvezi = useCallback(() => setRocno(n => n + 1), [])
  return { podatki: stanje.podatki, napaka: stanje.napaka, nalaga: Boolean(pot) && stanje.pot !== pot, osvezi }
}

/** Slovensko stetje: sklon(3, 'dogodek', 'dogodka', 'dogodki', 'dogodkov') */
export function sklon(n, ena, dve, tri, pet) {
  const o = n % 100
  return o === 1 ? ena : o === 2 ? dve : o === 3 || o === 4 ? tri : pet
}

export function parametri(vrednosti) {
  return new URLSearchParams(Object.entries(vrednosti).filter(([, v]) => v !== '' && v != null)).toString()
}

// ---------- oznake in datumi ----------

export const SPORTI = { FOOTBALL: 'Nogomet', F1: 'Formula 1', BASKETBALL: 'Košarka' }
export const STATUSI = {
  SCHEDULED: 'Prihaja', LIVE: 'V živo', FINISHED: 'Končano', POSTPONED: 'Prestavljeno', CANCELLED: 'Odpovedano',
}

/** Zacetek dogodka v lokalnem casu; zaledje hrani UTC. */
export const zacetek = d => new Date(d.ura ? `${d.datum}T${d.ura.slice(0, 5)}:00Z` : `${d.datum}T00:00:00`)

/** YYYY-MM-DD po lokalnem casu */
export function isoDan(datum) {
  return `${datum.getFullYear()}-${String(datum.getMonth() + 1).padStart(2, '0')}-${String(datum.getDate()).padStart(2, '0')}`
}
export function plusDni(datum, n) {
  const d = new Date(datum)
  d.setDate(d.getDate() + n)
  return d
}
export function ponedeljek(datum) {
  const d = new Date(datum.getFullYear(), datum.getMonth(), datum.getDate())
  return plusDni(d, -((d.getDay() + 6) % 7))
}

const oblika = moznosti => {
  const f = new Intl.DateTimeFormat('sl-SI', moznosti)
  return d => f.format(d)
}
export const dolgDatum = oblika({ weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })
export const kratekDatum = oblika({ day: 'numeric', month: 'numeric', year: 'numeric' })
export const dvaDela = oblika({ weekday: 'short' })
export const danMesec = oblika({ day: 'numeric', month: 'numeric' })
export const cas = oblika({ hour: '2-digit', minute: '2-digit' })
export const datumCas = oblika({ day: 'numeric', month: 'numeric', hour: '2-digit', minute: '2-digit' })
