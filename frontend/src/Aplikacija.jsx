import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react'
import { useApi } from './api.js'

const Kontekst = createContext(null)
export const useAplikacija = () => useContext(Kontekst)

/**
 * Skupno stanje: izbrani uporabnik, sporocila na dnu zaslona in povezava z event busom (SSE).
 * "razlicica" se poveca ob vsaki spremembi podatkov v zaledju, da se odprte strani osvezijo.
 */
export function AplikacijaProvider({ children }) {
  const [razlicica, setRazlicica] = useState({ dogodki: 0, viri: 0, obvestila: 0 })
  const [sporocila, setSporocila] = useState([])
  const [povezan, setPovezan] = useState(false)
  const [uporabnikId, setUporabnikId] = useState(() => Number(localStorage.getItem('uporabnik')) || null)
  const stevec = useRef(0)

  const uporabniki = useApi('/api/uporabniki', razlicica.viri)
  const uporabnik = uporabniki.podatki?.find(u => u.id === uporabnikId) ?? uporabniki.podatki?.[0] ?? null
  const izbranId = useRef(null)
  useEffect(() => { izbranId.current = uporabnik?.id ?? null }, [uporabnik])

  const sporoci = useCallback((besedilo, vrsta = 'info') => {
    const id = ++stevec.current
    setSporocila(s => [...s.slice(-2), { id, besedilo, vrsta }])
    setTimeout(() => setSporocila(s => s.filter(x => x.id !== id)), 6000)
  }, [])

  const povecaj = useCallback(kljuc => setRazlicica(r => ({ ...r, [kljuc]: r[kljuc] + 1 })), [])

  useEffect(() => {
    let tok
    let prekinjen = false
    const obOdprtju = () => {
      setPovezan(true)
      // med izpadom smo lahko kaj zamudili
      if (prekinjen) ['dogodki', 'viri', 'obvestila'].forEach(povecaj)
      prekinjen = false
    }
    const obNapaki = () => { prekinjen = true; setPovezan(false) }
    const obSporocilu = e => {
      const { vrsta, podatki } = JSON.parse(e.data)
      if (vrsta === 'vir') {
        povecaj('viri')
        if (podatki.vir === 'ESPN' || podatki.vir === 'JOLPICA') povecaj('dogodki')
      } else if (vrsta === 'dogodek') {
        povecaj('dogodki')
      } else if (vrsta === 'obvestilo' && podatki.uporabnikId === izbranId.current) {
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
    const obVrnitvi = e => { if (e.persisted) { prekinjen = true; povezi() } }
    povezi()
    addEventListener('pagehide', obOdhodu)
    addEventListener('pageshow', obVrnitvi)
    return () => {
      removeEventListener('pagehide', obOdhodu)
      removeEventListener('pageshow', obVrnitvi)
      tok.close()
    }
  }, [povecaj, sporoci])

  const izberiUporabnika = useCallback(id => {
    localStorage.setItem('uporabnik', id)
    setUporabnikId(Number(id))
  }, [])

  const vrednost = useMemo(() => ({
    razlicica, povecaj, sporoci, povezan, uporabnik, izberiUporabnika,
    uporabniki: uporabniki.podatki ?? [], osveziUporabnike: uporabniki.osvezi,
  }), [razlicica, povecaj, sporoci, povezan, uporabnik, izberiUporabnika, uporabniki.podatki, uporabniki.osvezi])

  return (
    <Kontekst.Provider value={vrednost}>
      {children}
      <div className="sporocila" role="status">
        {sporocila.map(s => <p key={s.id} className={s.vrsta}>{s.besedilo}</p>)}
      </div>
    </Kontekst.Provider>
  )
}
