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

Ob prvem obisku ustvarite račun z uporabniškim imenom in geslom, nato izberete športe ter pri nogometu in košarki še ekipe. Nato se odpre vaš urnik.

Ob prvem zagonu se tekme prenesejo v približno 15 sekundah, scraping strani formula1.com pa traja dobro minuto. Podatki ostanejo v `backend/baza/`, zato je naslednji zagon takojšen. Če imate bazo iz starejše različice, mapo `backend/baza/` izbrišite, saj se je shema spremenila.

Za AI vodič v `backend/.env` vpišite ključ `OPENROUTER_API_KEY` (glej `backend/.env.example`). Brez njega vse ostalo deluje. Dovoljeni so samo brezplačni modeli: zaledje se z modelom brez pripone `:free` ne zažene.

## Zunanji viri

| Vir | Podatki | Tehnologija | Osveževanje |
|-----|---------|-------------|-------------|
| ESPN | tekme in rezultati: Premier League, La Liga, Bundesliga, Serie A, NBA | REST / JSON | 10 min |
| Jolpica-F1 | koledar sej in zmagovalci dirk | REST / JSON | 6 h |
| formula1.com | vozniki, moštva, proge | web scraping (jsoup) | 24 h |
| fiaformula2.com, fiaformula3.com | lestvice voznikov in moštev F2 in F3 | web scraping (jsoup) | 12 h |
| SURS (SiStat) | športna aktivnost v Sloveniji | PC-Axis | 24 h |
| BBC Sport | novice | RSS / XML | 15 min |
| OpenRouter | vodič po dirkaškem vikendu | LLM (JSON shema) | ob vprašanju |

Intervali so v `application-web.properties`. Zaledje vsako minuto preveri, kateri vir je zastarel. Če prenos ne uspe, ostanejo stari podatki, poskus pa se ponovi čez 5 minut.

## Kje je katera tehnologija

| Tehnologija | Uporaba v aplikaciji |
|-------------|----------------------|
| XML in JSON (naloga 1) | »Moj urnik«: uvoz dogodkov iz XML in izvoz prikazanih dogodkov v XML ali JSON |
| Razčlenjevanje HTML (naloga 2) | stran »Formula 1« in lestvice F1, F2, F3 |
| Odprti podatki, PC-Axis (naloga 3) | stran »Slovenija« |
| LLM (naloga 4) | »Formula 1«, zavihek »AI vodič« |
| gRPC (naloga 5) | »Moj urnik«: dogodki izbranih športov in ekip, iskanje in filtri; gumb »Predvajaj razpored« uporablja server-side streaming |
| Poimenovane cevi (naloga 7) | »Lestvice« za nogomet in košarko: C# strežnik izračuna lestvico iz pravih tekem v bazi |
| Event bus | obvestila in samodejno osveževanje strani |

## Event bus

Zaledje uporablja Springov event bus (`ApplicationEventPublisher` in `@EventListener`). Pošiljatelj ne pozna poslušalcev:

```mermaid
flowchart LR
    DS[DogodkiService] -->|DogodekSprememba| BUS((event bus))
    OS[OsvezevanjeService] -->|VirOsvezen| BUS
    BUS --> OP[ObvestilaPoslusalec<br/>shrani obvestila naročnikom]
    BUS --> TC[TokController<br/>SSE v brskalnik]
    OP -->|NovoObvestilo| BUS
```

Preizkus: na strani »Moj urnik« dodajte dogodek, nato mu nastavite stanje »Končano«. Obvestilo se pojavi takoj.

## Prijava

- `POST /api/racun` ustvari račun, `POST /api/racun/prijava` in `/odjava` začneta in končata sejo, `GET /api/racun` vrne prijavljenega uporabnika.
- V bazi je samo zgoščeno geslo (BCrypt).
- Seja je v piškotku `HttpOnly`, `SameSite=Strict` in velja 30 dni ali do ponovnega zagona zaledja.
- Razred `Seja` brez prijave zavrne vse ostale poti pod `/api` (401). Uporabnika vedno določi seja, zato drugih urnikov, obvestil in ročnih dogodkov ni mogoče brati ali spreminjati.
- Naslov koledarja ICS deluje brez prijave, ker ga bere zunanji koledar. Varuje ga naključen žeton v naslovu.

## Kaj lahko uporabnik naredi

- ustvari račun, se prijavi in izbere športe in ekipe; šport brez izbrane ekipe (in vedno F1) spremlja v celoti
- na domači strani vidi samo dogodke, ki jih spremlja, in jih filtrira po športu, ekipi, stanju, tednu ali celi sezoni
- dodaja, ureja in briše svoje dogodke (dogodki iz zunanjih virov so zaklenjeni, ročni ne vplivajo na lestvice)
- kadarkoli spremeni izbiro v meniju računa (zgoraj desno), kjer se tudi odjavi; račun lahko izbriše
- se na svoj urnik naroči prek naslova ICS
- pregleduje lestvice in novice izbranih športov, podatke o F1 in odprte podatke o Sloveniji

## Omejitve

- Povezava je brez HTTPS, zato zaledje in gRPC poslušata samo na `127.0.0.1`. gRPC poleg tega sprejme le klice zaledja (naključen ključ ob vsakem zagonu).
- Račun brez gesla iz starejše različice prevzame, kdor se prvi registrira z njegovim imenom.
- Pozabljenega gesla ni mogoče ponastaviti, ker račun nima e-naslova.
- Urnik F1 je iz Jolpice, ki koledar nove sezone objavi pozneje kot formula1.com. Do takrat so datumi dirk na strani »Formula 1«.
- Naslov ICS na `localhost` deluje za koledar na istem računalniku (npr. Outlook). Google Koledar ga ne doseže, zato za Google uporabite »Prenesi ICS« in uvoz.
- ESPN nima uradne dokumentacije za ta API. Adapter je en razred (`EspnOdjemalec`), zato se da zamenjati s football-data.org in balldontlie, ki zahtevata ključ.
- Neposrednega vpisa v Google Calendar in obvestil v Telegram iz prvotnega načrta ni. Obvestila so v aplikaciji.

## Testi

```powershell
cd backend; .\mvnw.cmd test
```
