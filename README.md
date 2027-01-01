# SportSync – pametni sistem za spremljanje več športov na enem mestu

## 1. Opis projekta

SportSync je spletna aplikacija, v kateri uporabnik izbere športe in ekipe, ki jih spremlja. Sistem iz več zunanjih športnih API-jev samodejno pridobiva njihove dogodke (tekme, dirke), jih vpisuje v uporabnikov koledar (Google Calendar ali Apple Calendar) in po koncu vsakega dogodka prikaže obvestilo z rezultatom.

**Problem:** športni navdušenec, ki spremlja npr. nogometni klub, Formulo 1 in NBA ekipo, mora razpored preverjati v več različnih aplikacijah. SportSync zbere vse dogodke na enem mestu, v koledarju, ki ga uporabnik že uporablja.

### Glavne funkcionalnosti

| Funkcionalnost | Opis |
|----------------|------|
| Račun in prijava | uporabniško ime in geslo; vsak vidi samo svoj urnik, obvestila in dogodke |
| Izbira športov in ekip | ob prvi prijavi uporabnik izbere nogomet, Formulo 1 ali košarko, pri nogometu in košarki tudi ekipe; izbiro lahko kadarkoli spremeni |
| Moj urnik | domača stran s tedenskim pregledom, iskanjem in filtri; prikaže samo dogodke, ki jih uporabnik spremlja |
| Lastni dogodki | dodajanje, urejanje in brisanje, uvoz iz XML ter izvoz urnika v XML ali JSON |
| Obvestila | ko se spremljana tekma ali dirka konča ali prestavi, se obvestilo takoj pojavi v aplikaciji |
| Koledar ICS | osebni naslov za naročnino v koledarski aplikaciji ali prenos datoteke |
| Lestvice | lige izbranih športov s statistiko ekip; F1, F2 in F3 z vozniki in konstruktorji |
| Formula 1 | proge, moštva in AI vodič, ki oceni, katere seje so vredne ogleda |
| Novice | športne novice, omejene na izbrane športe |
| Slovenija | odprti podatki o športni aktivnosti prebivalcev |

### Pokritost

- **Nogomet:** Premier League, La Liga, Bundesliga, Serie A
- **Formula 1:** vse seje sezone; za Formulo 2 in 3 lestvice
- **Košarka:** NBA

---

## 2. Arhitektura

Sistem sestavljajo **zaledje** (ena Spring Boot aplikacija), **spletni vmesnik** (React) in **strežnik za statistiko** (C#). Zaledje v ozadju prenaša podatke iz zunanjih virov in jih shrani v bazo, zato vmesnik ob ogledu ne čaka nanje.

```mermaid
flowchart LR
    U([Uporabnik]) --> FE[Spletni vmesnik<br/>React + Vite]
    FE -->|REST / JSON| API
    API -->|SSE| FE

    subgraph Zaledje [Zaledje - Spring Boot]
        API[REST API<br/>in prijava]
        API <-->|gRPC| G[gRPC strežnik<br/>iskanje dogodkov]
        OS[Osveževanje virov]
        BUS((event bus))
        DB[(H2)]
        G --> DB
        API --> DB
        OS --> DB
        OS --> BUS
        BUS -->|obvestila| API
    end

    API <-->|poimenovana cev| PS[pipe-server<br/>C# / .NET]
    OS --> V[(Zunanji viri)]
    API -->|AI vodič| LLM[(OpenRouter)]
    API -->|ICS| K([Koledarska<br/>aplikacija])
```

### Zunanji viri

| Vir | Podatki | Tehnologija | Osveževanje |
|-----|---------|-------------|-------------|
| ESPN | tekme in rezultati nogometa in NBA | REST / JSON | 10 min |
| Jolpica-F1 | koledar sej in zmagovalci dirk | REST / JSON | 6 h |
| formula1.com | vozniki, moštva, proge | razčlenjevanje HTML | 24 h |
| fiaformula2.com, fiaformula3.com | lestvice F2 in F3 | razčlenjevanje HTML | 12 h |
| SURS (SiStat) | športna aktivnost v Sloveniji | PC-Axis | 24 h |
| BBC Sport | novice | RSS / XML | 15 min |
| OpenRouter | AI vodič, samo brezplačni modeli | LLM | ob vprašanju |

Če prenos ne uspe, ostanejo zadnji shranjeni podatki, zaledje pa poskusi znova čez 5 minut.

### Paketi zaledja

Paketi so v `backend/src/main/java/si/um/feri/sportsync`.

| Paket | Odgovornost |
|-------|-------------|
| `uporabnik` | registracija, prijava, seja, izbrani športi in ekipe |
| `sport` | ekipe in dogodki v bazi, prenos iz ESPN, lastni dogodki, uvoz in izvoz |
| `viri` | samodejno osveževanje zunanjih virov, novice |
| `obvestila` | obvestila ob koncu ali prestavitvi dogodka, sprotni tok v brskalnik |
| `koledar` | koledar ICS |
| `grpc`, `pipe` | gRPC strežnik in most zanj, odjemalec za strežnik C# |
| `scraper`, `opendata`, `llm`, `xmljson` | razčlenjevanje HTML, PC-Axis, jezikovni model, XML in JSON |

---

## 3. Kako deluje

**Uporabnik izbere, kaj spremlja.** Po registraciji izbere športe in ekipe. Šport brez izbrane ekipe spremlja v celoti, prav tako vedno Formulo 1. Urnik, lestvice in novice se prilagodijo izbiri.

**Podatki se osvežujejo sami.** Zaledje vsako minuto preveri, kateri vir je zastarel, in prenese nove podatke. Odprte strani se nato osvežijo brez ponovnega nalaganja.

**Obvestilo pride takoj.** Ko prenos zazna končano ali prestavljeno tekmo, se sprememba objavi na event bus. Poslušalec shrani obvestilo vsem, ki dogodek spremljajo, in ga pošlje v njihov brskalnik.

---

## 4. Tehnologije

| Del | Tehnologija |
|-----|-------------|
| Zaledje | Java 17+, Spring Boot 4 (Web MVC, Data JPA) |
| Baza | H2 v datoteki `backend/baza/` |
| Prijava | gesla BCrypt, seja v piškotku `HttpOnly` |
| Spletni vmesnik | React 19, Vite 8 |
| Statistika | C# / .NET 10, poimenovane cevi |
| Komunikacija | REST, Server-Sent Events, gRPC (protobuf) |
| Event bus | Spring `ApplicationEventPublisher` |
| Razčlenjevanje HTML | jsoup |

---

## 5. Zagon

Potrebujete JDK 17 ali novejši, Node.js 20.19 ali novejši in .NET SDK 10.

```powershell
.\zazeni.ps1
```

Skripta v ločenih oknih zažene strežnik C#, zaledje in vmesnik ter odpre http://localhost:5173. Ob prvem zagonu se podatki prenašajo približno minuto.

Za AI vodič v `backend/.env` vpišite `OPENROUTER_API_KEY` (glej [primer](backend/.env.example)). Brez njega deluje vse ostalo.

Testi zaledja:

```powershell
cd backend; .\mvnw.cmd test
```

---

## 6. Dokumentacija

- [Naloga 6: Spletna aplikacija](README-naloga6.md) – podroben opis celotne aplikacije in omejitve
- [Naloga 1: XML in JSON](backend/README-naloga1.md)
- [Naloga 2: Parser](backend/README-naloga2.md)
- [Naloga 3: Odprti podatki (PC-Axis) in vizualizacija](backend/README-naloga3.md)
- [Naloga 4: Podatki iz LLM (F1 spored + OpenRouter)](backend/README-naloga4.md)
- [Naloga 5: gRPC (dogodki prek protobuf + server-side streaming)](backend/README-naloga5.md)
- [Naloga 7: Poimenovane cevi (C# strežnik za lestvice in statistiko)](backend/README-naloga7.md)

Iz začetnega načrta, ki se od izdelane aplikacije deloma razlikuje: [opis podatkov](podatki.md) in [zunanje storitve](zunanje-storitve.md).

---

## 7. Omejitve in možne nadgradnje

- Aplikacija je brez HTTPS in zato dostopna samo z istega računalnika. Google Koledar naslova ICS zato ne doseže, uporabite prenos datoteke.
- Pozabljenega gesla ni mogoče ponastaviti.
- Še ni izdelano: neposreden vpis v Google Calendar (OAuth), tedenski pregled, nogometne lige zunaj navedenih štirih.
