# Naloga 6: spletna aplikacija

Spletna aplikacija združi vse prejšnje naloge: zaledje (Spring Boot) iz zunanjih virov polni bazo H2, uporabniški vmesnik (React + Vite) pa podatke prikaže, filtrira in ureja.

## Zagon

Potrebujete JDK 17 ali novejši, Node.js 20.19 ali novejši in .NET SDK 10.

```powershell
.\zazeni.ps1
```

Skripta odpre tri okna in stran http://localhost:5173. Ročno:

```powershell
dotnet run --project pipe-server                                        # C# strežnik (lestvice)
cd backend;  .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=web"  # zaledje, port 8080
cd frontend; npm install; npm run dev                                   # vmesnik, port 5173
```

Ob prvem zagonu se tekme prenesejo v približno 15 sekundah, scraping strani formula1.com pa traja dobro minuto. Podatki ostanejo v `backend/baza/`, zato je naslednji zagon takojšen.

Za AI vodič v `backend/.env` vpišite ključ `OPENROUTER_API_KEY` (glej `backend/.env.example`). Brez njega vse ostalo deluje.

## Zunanji viri

| Vir | Podatki | Tehnologija | Osveževanje |
|-----|---------|-------------|-------------|
| ESPN | tekme in rezultati: Premier League, La Liga, Bundesliga, Serie A, NBA | REST / JSON | 10 min |
| Jolpica-F1 | koledar sej in zmagovalci dirk | REST / JSON | 6 h |
| formula1.com | vozniki, moštva, proge | web scraping (jsoup) | 24 h |
| SURS (SiStat) | športna aktivnost v Sloveniji | PC-Axis | 24 h |
| BBC Sport | novice | RSS / XML | 15 min |
| OpenRouter | vodič po dirkaškem vikendu | LLM (JSON shema) | ob vprašanju |

Intervali so v `application-web.properties`. Zaledje vsako minuto preveri, kateri vir je zastarel. Če prenos ne uspe, ostanejo stari podatki, poskus pa se ponovi čez 5 minut. Vsak vir se lahko osveži tudi ročno na strani »Viri podatkov«.

## Kje je katera tehnologija

| Tehnologija | Uporaba v aplikaciji |
|-------------|----------------------|
| XML in JSON (naloga 1) | uvoz dogodkov iz XML, izvoz filtriranih dogodkov v XML ali JSON, začetni uporabniki iz `uporabniki.xml` |
| Razčlenjevanje HTML (naloga 2) | stran »Formula 1« |
| Odprti podatki, PC-Axis (naloga 3) | stran »Slovenija« |
| LLM (naloga 4) | »Formula 1«, zavihek »AI vodič« |
| gRPC (naloga 5) | iskanje in filtriranje dogodkov; gumb »Predvajaj razpored« uporablja server-side streaming |
| Poimenovane cevi (naloga 7) | stran »Lestvice«: C# strežnik izračuna lestvico iz pravih tekem v bazi |
| Event bus | obvestila in samodejno osveževanje strani |

## Event bus

Zaledje uporablja Springov event bus (`ApplicationEventPublisher` in `@EventListener`). Pošiljatelj ne pozna poslušalcev:

```mermaid
flowchart LR
    DS[DogodkiService] -->|DogodekSprememba| BUS((event bus))
    OS[OsvezevanjeService] -->|VirOsvezen| BUS
    BUS --> OP[ObvestilaPoslusalec<br/>shrani obvestila naročnikom]
    BUS --> TC[TokController<br/>SSE v brskalnik]
    BUS --> ZU[ZacetniUporabniki<br/>uvoz iz XML]
    OP -->|NovoObvestilo| BUS
```

Preizkus: na strani »Dogodki« dodajte tekmo ekipe, ki jo izbrani uporabnik spremlja, nato ji nastavite stanje »Končano« in rezultat. Obvestilo se pojavi takoj, sporočila pa so vidna na strani »Viri podatkov«.

## Kaj lahko uporabnik naredi

- išče in filtrira dogodke po športu, ekipi, stanju, tednu ali celi sezoni
- dodaja, ureja in briše svoje dogodke (dogodki iz zunanjih virov so zaklenjeni, ročni ne vplivajo na lestvice)
- izbere ekipe, ki jih spremlja, in se na svoj koledar naroči prek naslova ICS
- pregleduje lestvice, statistiko ekip, F1, novice in odprte podatke

## Omejitve

- Prijave ni: uporabnik se izbere v glavi strani. Zaledje in gRPC zato poslušata samo na `127.0.0.1`.
- Naslov ICS na `localhost` deluje za koledar na istem računalniku (npr. Outlook). Google Koledar ga ne doseže, zato za Google uporabite »Prenesi ICS« in uvoz.
- ESPN nima uradne dokumentacije za ta API. Adapter je en razred (`EspnOdjemalec`), zato se da zamenjati s football-data.org in balldontlie, ki zahtevata ključ.
- Telegram in neposreden vpis v Google Calendar iz prvotnega načrta nista izdelana. Obvestila so v aplikaciji.

## Testi

```powershell
cd backend; .\mvnw.cmd test
```
