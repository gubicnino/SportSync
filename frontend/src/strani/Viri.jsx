import { datumCas, klic, useApi } from '../api.js'
import { useAplikacija } from '../Aplikacija.jsx'
import { Stanje } from '../deli/Skupno.jsx'

const interval = min => (min >= 60 ? `${min / 60} h` : `${min} min`)
const VRSTE = { DODAN: 'Dodan', UREJEN: 'Urejen', IZBRISAN: 'Izbrisan', PRESTAVLJEN: 'Prestavljen', KONCAN: 'Končan' }

function opis({ vrsta, podatki: p }) {
  if (vrsta === 'vir') return p.napaka ? `Vir ${p.vir} ni osvežen: ${p.napaka}` : `Vir ${p.vir} osvežen: ${p.opis}`
  if (vrsta === 'dogodek') return `${VRSTE[p.vrsta] ?? p.vrsta} dogodek: ${p.naslov}`
  return `Obvestilo uporabniku: ${p.besedilo}`
}

export default function Viri() {
  const { razlicica, povecaj, sporoci } = useAplikacija()
  const viri = useApi('/api/viri', razlicica.viri)
  const cev = useApi('/api/pipe/stanje', razlicica.viri)
  const grpc = useApi('/api/grpc/dogodki', razlicica.dogodki)
  const dnevnik = useApi('/api/tok/zadnja', razlicica.viri + razlicica.dogodki + razlicica.obvestila)

  async function osvezi(id) {
    try {
      await klic(`/api/viri/${id}/osvezi`, { metoda: 'POST' })
      povecaj('viri')
    } catch (e) {
      sporoci(e.message, 'slabo')
    }
  }
  return (
    <>
      <div className="naslovna"><h1>Viri podatkov</h1></div>
      <Stanje napaka={viri.napaka} nalaga={viri.nalaga}>
        <div className="drsi">
          <table>
            <thead><tr><th className="levo">Podatki</th><th className="levo">Tehnologija</th><th className="levo">Zadnja osvežitev</th><th>Interval</th><th className="levo">Stanje</th><th /></tr></thead>
            <tbody>
              {viri.podatki?.map(v => (
                <tr key={v.id}>
                  <td className="levo"><b>{v.naziv}</b><br /><span className="tiho">{new URL(v.url).host}</span></td>
                  <td className="levo">{v.tehnologija}</td>
                  <td className="levo">{v.osvezeno ? datumCas(new Date(v.osvezeno)) : 'še nikoli'}</td>
                  <td>{interval(v.intervalMin)}</td>
                  <td className="levo opis">{v.napaka ? <span className="slabo">Napaka: {v.napaka}</span> : v.opis}</td>
                  <td><button disabled={v.vTeku} onClick={() => osvezi(v.id)}>{v.vTeku ? 'Prenašam …' : 'Osveži'}</button></td>
                </tr>
              ))}
              <tr>
                <td className="levo"><b>AI vodič po Formuli 1</b><br /><span className="tiho">openrouter.ai</span></td>
                <td className="levo">LLM / JSON shema</td><td className="levo">ob vsakem vprašanju</td><td /><td /><td />
              </tr>
            </tbody>
          </table>
        </div>
      </Stanje>
      <div className="grafa">
        <section>
          <h2>Notranje povezave</h2>
          <dl>
            <dt>gRPC</dt>
            <dd>{grpc.podatki ? `${grpc.podatki.skupaj} dogodkov, ${Math.round(grpc.podatki.velikostProtobufB / 1024)} kB v ${Math.round(grpc.podatki.trajanjeUs / 1000)} ms` : grpc.napaka ?? 'preverjam …'}</dd>
            <dt>Poimenovana cev</dt>
            <dd>{!cev.podatki ? cev.napaka ?? 'preverjam …' : cev.podatki.povezan
              ? `C# strežnik odgovarja (${cev.podatki.latencaMs} ms)`
              : <span className="slabo">C# strežnik ne teče. Zaženite: dotnet run --project pipe-server</span>}</dd>
          </dl>
        </section>
        <section>
          <h2>Event bus</h2>
          <Stanje napaka={dnevnik.napaka} nalaga={dnevnik.nalaga} prazno={!dnevnik.podatki?.length && 'Od zagona zaledja še ni sporočil.'}>
            <ul className="obvestila dnevnik">
              {dnevnik.podatki?.map((s, i) => <li key={s.cas + i}>{opis(s)}<time>{datumCas(new Date(s.cas))}</time></li>)}
            </ul>
          </Stanje>
        </section>
      </div>
    </>
  )
}
