import { SPORTI, STATUSI, cas, zacetek } from '../api.js'

export function Stanje({ napaka, nalaga, prazno, children }) {
  if (napaka) return <p className="napaka" role="alert">{napaka}</p>
  if (nalaga) return <p className="tiho">Nalagam …</p>
  if (prazno) return <p className="prazno">{prazno}</p>
  return children
}

export function Izbira({ oznaka, vrednost, moznosti, ob }) {
  return (
    <div className="izbira" role="group" aria-label={oznaka}>
      {moznosti.map(([v, ime]) => (
        <button key={v} type="button" aria-pressed={v === vrednost} onClick={() => ob(v)}>{ime}</button>
      ))}
    </div>
  )
}

export function Grb({ url, velikost = 22 }) {
  return url
    ? <img className="grb" src={url} alt="" width={velikost} height={velikost} loading="lazy" />
    : <span className="grb" style={{ width: velikost, height: velikost }} />
}

function Ekipa({ ekipa, tocke, zmaga }) {
  return (
    <span className={zmaga ? 'ekipa zmaga' : 'ekipa'}>
      <Grb url={ekipa.grbUrl} /><span>{ekipa.ime}</span>{tocke != null && <b>{tocke}</b>}
    </span>
  )
}

/** Ena vrstica razporeda. Rezultat je iz gRPC (besedilo "2 : 1") ali iz REST (dve stevili). */
export function Vrstica({ d, children }) {
  const izBesedila = /^(\d+) : (\d+)$/.exec(d.rezultat ?? '')
  const a = d.rezultatDomaci ?? (izBesedila && Number(izBesedila[1]))
  const b = d.rezultatGostje ?? (izBesedila && Number(izBesedila[2]))
  const koncan = d.status === 'FINISHED'
  const zmagovalec = d.zmagovalec ?? (d.rezultat?.startsWith('1. ') ? d.rezultat.slice(3) : null)
  return (
    <li className={`vrstica ${d.sport}`}>
      <time dateTime={zacetek(d).toISOString()}>{d.ura ? cas(zacetek(d)) : 'cel dan'}</time>
      <div className="vsebina">
        {d.domaci && d.gostje ? (
          <>
            <Ekipa ekipa={d.domaci} tocke={a} zmaga={koncan && a > b} />
            <Ekipa ekipa={d.gostje} tocke={b} zmaga={koncan && b > a} />
          </>
        ) : (
          <>
            <strong>{d.naslov}</strong>
            {zmagovalec && <span>Zmagovalec: {zmagovalec}</span>}
          </>
        )}
      </div>
      <div className="podrobno">
        <span>{d.tekmovanje || SPORTI[d.sport]}</span>
        <span className="tiho">{d.prizorisce}</span>
      </div>
      <span className={`status ${d.status}`}>{STATUSI[d.status] ?? d.status}</span>
      <span className="ukazi">{children}</span>
    </li>
  )
}
