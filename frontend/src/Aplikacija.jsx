import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react'
import { klic } from './api.js'

const Kontekst = createContext(null)
export const useAplikacija = () => useContext(Kontekst)

/**
 * Skupno stanje: prijavljeni uporabnik, sporocila na dnu zaslona in povezava z event busom (SSE).
 * "razlicica" se poveca ob vsaki spremembi podatkov v zaledju, da se odprte strani osvezijo.
 */
export function AplikacijaProvider({ children }) {
  const [razlicica, setRazlicica] = useState({ dogodki: 0, viri: 0, obvestila: 0 })
  const [sporocila, setSporocila] = useState([])
  const [povezan, setPovezan] = useState(true)
  const [uporabnik, setUporabnik] = useState() // undefined = se ne vemo, null = ni prijavljen
  const [poskus, setPoskus] = useState(0)
  const stevec = useRef(0)
  const prekinjen = useRef(false)

  const sporoci = useCallback((besedilo, vrsta = 'info') => {
    const id = ++stevec.current
    setSporocila(s => [...s.slice(-2), { id, besedilo, vrsta }])
    setTimeout(() => setSporocila(s => s.filter(x => x.id !== id)), 6000)
  }, [])

  const povecaj = useCallback(kljuc => setRazlicica(r => ({ ...r, [kljuc]: r[kljuc] + 1 })), [])
  const poskusiZnova = useCallback(() => setPoskus(n => n + 1), [])

  // kdo je prijavljen; ponovi se, dokler zaledje ne odgovori, in ob vsaki zavrnitvi (401)
  useEffect(() => {
    let veljaven = true
    let cakanje
    klic('/api/racun').then(
      u => { if (veljaven) { setUporabnik(u); setPovezan(true) } },
      () => { if (veljaven) { setPovezan(false); cakanje = setTimeout(poskusiZnova, 3000) } },
    )
    return () => { veljaven = false; clearTimeout(cakanje) }
  }, [poskus, poskusiZnova])
  useEffect(() => {
    addEventListener('niprijave', poskusiZnova)
    return () => removeEventListener('niprijave', poskusiZnova)
  }, [poskusiZnova])

  const id = uporabnik?.id
  useEffect(() => {
    if (!id) return
    let tok
    let cakanje
    const obOdprtju = () => {
      setPovezan(true)
      // med izpadom smo lahko kaj zamudili
      if (prekinjen.current) ['dogodki', 'viri', 'obvestila'].forEach(povecaj)
      prekinjen.current = false
    }
    const obNapaki = () => {
      prekinjen.current = true
      setPovezan(false)
      // po zavrnjenem zahtevku brskalnik ne poskusa vec sam; preverimo prijavo in odpremo nov tok
      if (tok.readyState === EventSource.CLOSED) cakanje = setTimeout(poskusiZnova, 3000)
    }
    const obSporocilu = e => {
      const { vrsta, podatki } = JSON.parse(e.data)
      if (vrsta === 'vir') {
        povecaj('viri')
        if (podatki.vir === 'ESPN' || podatki.vir === 'JOLPICA') povecaj('dogodki')
      } else if (vrsta === 'dogodek') {
        povecaj('dogodki')
      } else if (vrsta === 'obvestilo') {
        povecaj('obvestila')
        sporoci(podatki.besedilo, 'obvestilo')
      }
    }
    const povezi = () => {
      tok?.close()
      tok = new EventSource('/api/tok')
      tok.onopen = obOdprtju
      tok.onerror = obNapaki
      tok.onmessage = obSporocilu
    }
    // Brskalnik dovoli le 6 povezav na streznik. Zapuscena stran (shranjena za gumb "nazaj") bi
    // svojo obdrzala, zato jo zapremo in ob vrnitvi odpremo znova.
    const obOdhodu = () => tok.close()
    const obVrnitvi = e => { if (e.persisted) { prekinjen.current = true; povezi() } }
    povezi()
    addEventListener('pagehide', obOdhodu)
    addEventListener('pageshow', obVrnitvi)
    return () => {
      removeEventListener('pagehide', obOdhodu)
      removeEventListener('pageshow', obVrnitvi)
      clearTimeout(cakanje)
      tok.close()
    }
  }, [id, poskus, povecaj, poskusiZnova, sporoci])

  const odjavi = useCallback(async () => {
    try {
      await klic('/api/racun/odjava', { metoda: 'POST' })
      setUporabnik(null)
    } catch (e) {
      sporoci(e.message, 'slabo')
    }
  }, [sporoci])

  const vrednost = useMemo(() => ({
    razlicica, povecaj, sporoci, povezan, uporabnik, nastaviUporabnika: setUporabnik, odjavi,
  }), [razlicica, povecaj, sporoci, povezan, uporabnik, odjavi])

  return (
    <Kontekst.Provider value={vrednost}>
      {children}
      <div className="sporocila" role="status">
        {sporocila.map(s => <p key={s.id} className={s.vrsta}>{s.besedilo}</p>)}
      </div>
    </Kontekst.Provider>
  )
}
