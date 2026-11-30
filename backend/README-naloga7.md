# Naloga 7: Poimenovane cevi – SportSync

Uporabnik na spletni strani izbere tekmovanje (Premier League, NBA …) in dobi **lestvico** s formo zadnjih petih tekem in povzetkom tekmovanja. S klikom na ekipo dobi še **statistiko ekipe**: doma/v gosteh, nize zmag, zadnje tekme in naslednjo tekmo. Izračun ne teče v aplikaciji SportSync, ampak v ločenem procesu **SportSync Stats Engine** (C#/.NET), s katerim se aplikacija pogovarja prek **poimenovane cevi** (named pipe).

## Arhitektura

Brskalnik do cevi ne more, zato vmes stoji REST most (Spring), ki je **odjemalec cevi**. Spring prebere tekme iz XML (naloga 1 + [data/rezultati-sezona.xml](data/rezultati-sezona.xml)), jih pošlje strežniku, ta pa vrne izračun.

```mermaid
sequenceDiagram
    actor U as Uporabnik
    participant S as Stran (pipe/index.html)
    participant M as PipeMostController<br/>(odjemalec cevi, :8080)
    participant C as SportSync Stats Engine<br/>(C#, \\.\pipe\sportsync-stats)

    loop vsake 3 s
        S->>M: GET /api/pipe/stanje
        M->>C: PING
        C-->>M: PONG (PID, .NET, št. zahtevkov)
    end
    U->>S: izbere »Premier League«
    S->>M: GET /api/pipe/lestvica?tekmovanje=Premier League
    M->>C: IZRACUNAJ_LESTVICO (16 tekem, pravila točkovanja)
    C-->>M: LESTVICA (vrstice, forma, povzetek, izpuščene tekme)
    M-->>S: JSON + meritve (trajanje, poskusi, bajti)
    U->>S: klik na ekipo
    S->>M: GET /api/pipe/ekipe/fd:57
    M->>C: STATISTIKA_EKIPE (tekme ekipe iz vseh tekmovanj)
    C-->>M: STATISTIKA
```

Cev je dvosmerna (`PipeDirection.InOut`) in v bajtnem načinu. Strežnik odpre več instanc iste cevi (privzeto 4), zato lahko hkrati streže več odjemalcev.

## Protokol

Cev je tok bajtov, zato ima vsako sporočilo okvir: **4-bajtna dolžina (big-endian) + JSON v UTF-8** (največ 4 MB). Vsak zahtevek ima `id` (UUID), ki ga odgovor vrne nazaj. Odjemalec preveri, da se ujema.

```json
{ "id": "6f1c…", "tip": "IZRACUNAJ_LESTVICO", "podatki": {
    "tekmovanje": "Premier League", "sport": "FOOTBALL",
    "pravila": { "tockeZmaga": 3, "tockeRemi": 1, "tockePoraz": 0, "dolzinaForme": 5 },
    "tekme": [ { "id": "fd:537812", "datum": "2026-10-18", "status": "FINISHED",
                 "domaci": { "id": "fd:57", "ime": "Arsenal", "kratkoIme": "ARS" },
                 "gostje": { "id": "fd:61", "ime": "Chelsea", "kratkoIme": "CHE" },
                 "rezultatDomaci": 2, "rezultatGostje": 1 }, … ] } }
```

| Zahtevek | Odgovor | Kaj strežnik izračuna |
|---|---|---|
| `PING` | `PONG` | ime, verzija, PID, čas zagona, število obdelanih zahtevkov |
| `IZRACUNAJ_LESTVICO` | `LESTVICA` | točke/zmage/remiji/porazi, dani:prejeti, razlika, % zmag, povprečja, forma (`Z`/`R`/`P`), povzetek (zmage domačih/gostov, remiji, najvišja zmaga, tekma z največ goli/koši), seznam neupoštevanih tekem z razlogom |
| `STATISTIKA_EKIPE` | `STATISTIKA` | skupaj / doma / v gosteh, najdaljši niz zmag, trenutni niz, tekme brez prejetega gola (nogomet), najboljša tekma, zadnjih 5 tekem, naslednja tekma |
| neveljaven | `NAPAKA` | `koda` (`NEVELJAVEN_ZAHTEVEK`, `NEZNAN_TIP`, `PROTOKOL`) + `sporocilo` |

Pravila razvrščanja se razlikujejo po športu. Nogomet se razvršča po točkah, gol razliki in danih golih, košarka (brez remijev) po odstotku zmag in razliki košev. Neodigrane, odpovedane in prestavljene tekme se ne upoštevajo in se vrnejo v `izpuscene`. Neveljavni podatki (negativen rezultat, ekipa igra sama s sabo, manjkajoča polja) vrnejo `NAPAKA`, strežnik pa teče naprej.

## Ko strežnik ni na voljo

| Situacija | Kaj se zgodi |
|---|---|
| Strežnik ni zagnan | Odjemalec poskusi 4-krat z naraščajočim zamikom (150, 300, 600 ms), nato vrne **503**. Stran pokaže rdeč indikator in »Ko se strežnik zažene, se podatki naložijo samodejno«. |
| Strežnik se zažene | Indikator (preverjanje s `PING` vsake 3 s) postane zelen in stran **sama ponovi** zahtevek, ki je prej padel. |
| Strežnik pade, ko so podatki že naloženi | Vrne se **zadnji znani rezultat** z rumenim opozorilom in časom izračuna. Ob vrnitvi strežnika se osveži. |
| Vse instance cevi zasedene | Enako kot pri nezagnanem strežniku: ponovni poskusi, nato 503. |
| Strežnik se poveže, a ne odgovori | Po `pipe.timeout-ms` (3 s) vrne **504**. Branje teče v ločeni niti, zato zahtevek nikoli ne obvisi. |
| Napačni podatki | Strežnik vrne `NAPAKA`, most vrne **400** z opisom. |

Vsak zahtevek odpre svojo povezavo, zato ponovni zagon strežnika ne pusti »mrtve« povezave na strani odjemalca.

## Koda

**C# strežnik** – [../pipe-server/](../pipe-server/) (.NET 10, brez zunanjih paketov)

| Datoteka | Vloga |
|---|---|
| `Program.cs` | zagon, ena zanka `NamedPipeServerStream` na instanco (`WaitForConnectionAsync` → beri/obdelaj/piši), usmerjanje po tipu sporočila, dnevnik v konzoli, Ctrl+C |
| `Protokol.cs` | okvirjanje sporočil (dolžina + JSON), omejitev velikosti, `System.Text.Json` |
| `Izracun.cs` | izračun lestvice in statistike ekipe |
| `Modeli.cs` | zapisi (records) za zahtevke in odgovore |

**Java odjemalec** – `src/main/java/si/um/feri/sportsync/pipe/`

| Razred | Vloga |
|---|---|
| `Povezava` | odpre cev: v Windows `\\.\pipe\<ime>` kot datoteko (`RandomAccessFile`), v Linux/macOS Unix socket `/tmp/CoreFxPipe_<ime>` (tako .NET izvede cevi zunaj Windows) |
| `PipeOdjemalec` | okvir sporočila, ponovni poskusi z naraščajočim zamikom, rok za odgovor, preverjanje `id`, meritve |
| `CevException` | `Nedosegljiva` (503), `CasovnaOmejitev` (504), `NapakaStreznika` (400/502) |
| `StatistikaService` | pripravi tekme iz XML, pošlje zahtevek, hrani zadnji uspešen rezultat |
| `PipeMostController` | `/api/pipe/stanje`, `/tekmovanja`, `/lestvica?tekmovanje=`, `/ekipe/{id}` |
| `PipeConfig` | ustvari odjemalca in storitev (profil `pipe`) |

Stran: `src/main/resources/static/pipe/` (`index.html`, `app.js`).

## Zagon

Potreben je **.NET SDK 8 ali novejši** (`dotnet --list-sdks`; namestitev npr. `winget install Microsoft.DotNet.SDK.10`). Če imaš le SDK 8, v `pipe-server/SportSync.PipeServer.csproj` nastavi `net8.0`.

```powershell
# 1. terminal – strežnik
dotnet run --project pipe-server
# možnosti: -- --ime sportsync-stats --instance 4 --zamik-ms 0

# 2. terminal – aplikacija
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=pipe"
```

Nato v brskalniku odpri http://localhost:8080/pipe/index.html.

**Prikaz obravnave izpada:** najprej zaženi samo aplikacijo (rdeč indikator, 503 z obvestilom), nato zaženi strežnik (stran se sama poveže in naloži lestvico), nato strežnik ustavi s Ctrl+C (ostane zadnji znani rezultat z opozorilom). Za prikaz časovne omejitve zaženi strežnik z `-- --zamik-ms 5000` (rok odjemalca je 3 s → 504).

## Testi

```powershell
cd backend
.\mvnw.cmd test "-Dtest=PipeOdjemalecTest,StatistikaServiceTest"
```

Testi uporabljajo `LazniStreznik`, ki govori enak protokol prek `PipedInputStream`/`PipedOutputStream`. Preverijo okvir sporočila, sporočilo `NAPAKA`, ponovne poskuse (nedosegljiv strežnik in strežnik, ki se zažene med poskusi), časovno omejitev, napačen `id`, vsebino poslanih tekem, zadnji znani rezultat ob izpadu in `stanje` brez ponovnih poskusov.
