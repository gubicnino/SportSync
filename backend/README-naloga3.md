# Naloga 3: Odprti podatki (PC-Axis) – SportSync

Spletna stran z grafi o **športni aktivnosti prebivalstva Slovenije**. Podatki so iz Odprtih podatkov Slovenije v obliki **PC-Axis (.px)**, prebere jih lasten razčlenjevalnik v Javi, strežnik jih filtrira in agregira, stran pa jih ob nalaganju pridobi z REST API-ja in izriše s **Chart.js**. Za SportSync je to kontekst: koliko ljudi se sploh redno ukvarja s športom in kako se to spreminja s starostjo in skozi leta.

## Vir podatkov

| | |
|---|---|
| Tabela | SURS / SiStat **0887601S** – *Delež oseb (%) po pogostosti ukvarjanja s športno ali rekreativno telesno aktivnostjo, starostnih skupinah in spolu, Slovenija, večletno* |
| Izvor | Statistični urad RS (SURS), raziskava SILC |
| OPSI zapis | https://podatki.gov.si/dataset/surs0887601s |
| Datoteka .px | https://pxweb.stat.si/SiStatData/Resources/PX/Databases/Data/0887601S.PX |
| Licenca | CC BY 4.0 (vir: SURS) |
| Lokalna kopija | [data/0887601S.PX](data/0887601S.PX), prenesena 3. 11. 2026 (vir posodobljen 16. 4. 2026) |

| Dimenzija | Kategorije (koda) |
|---|---|
| LETO | 2022, 2025 |
| SPOL | SKUPAJ (`TOT`), Moški (`1`), Ženske (`2`) |
| STAROSTNA SKUPINA | SKUPAJ (`TOT`), 16-24 (`1`), 25-34 (`2`), 35-44 (`3`), 45-54 (`4`), 55-64 (`5`), 65+ (`6`) |
| POGOSTOST (stolpci) | Dvakrat ali večkrat na dan, Enkrat na dan, 4 do 6-krat na teden, 1 do 3-krat na teden, Manj kot enkrat na teden, Nikoli |

Vrednost je delež oseb (%) – skupaj 2 × 3 × 7 × 6 = 252 vrednosti.

## Razčlenjevalnik PC-Axis

Knjižnice iz navodil (Px.js, PCAxis.Core, Pyaxis …) niso za Javo, zato je parser lasten (`PxParser`). Datoteka PX je zaporedje stavkov `KLJUČ[jezik]("argument")=vrednost;`:

1. Kodna tabela se prebere iz `CODEPAGE` (SURS: `windows-1250`); brez tega bi bili šumniki pokvarjeni.
2. Glava se razdeli na stavke po `;`, ki ni znotraj narekovajev. Prevodi (`TITLE[en]`, `VALUES[en](...)`) se izpustijo.
3. `STUB` in `HEADING` določata dimenzije, `VALUES("…")` imena kategorij, `CODES("…")` kode. Niz, razdeljen čez več vrstic (`"začetek"` ⏎ `"konec"`), se združi.
4. Po `DATA=` sledijo števila v vrstnem redu kartezičnega produkta `STUB` × `HEADING` (zadnja dimenzija se spreminja najhitreje). `PxFile.vrednost(i, j, k, l)` izračuna odmik.
5. Simboli za manjkajoče podatke (`".."`, `"-"`, `"N"` …) postanejo `null` in so izpuščeni iz vsot.
6. Če število vrednosti ne ustreza produktu velikosti dimenzij, parser vrže napako (npr. ko strežnik namesto .px vrne HTML).

## Nalaganje

Ob zagonu `PxLoader` poskusi **živo prenesti** datoteko s strežnika SURS (časovna omejitev 10 s). Ob kakršnikoli napaki (omrežje, HTTP status, neveljavna datoteka) uporabi **lokalno kopijo** `data/0887601S.PX`, zato naloga deluje tudi brez interneta. Rezultat je v spominu, ob klicih API-ja se nič ne bere znova. Od kod so bili podatki naloženi, pove polje `vir.nalozeno` v odgovoru in noga strani.

## Obdelava podatkov (REST)

| Klic | Kaj vrne |
|---|---|
| `GET /api/opendata/sport-activity?leto=&spol=&starost=` | porazdelitev po pogostosti za izbrano kombinacijo + **vsota aktivnih vsaj 1-krat tedensko** (prve štiri pogostosti) |
| `GET /api/opendata/sport-activity?primerjava=leti&spol=&starost=` | za vsako pogostost delež v prvem in zadnjem letu ter **razliko v odstotnih točkah** (izračunano na strežniku) |
| `GET /api/opendata/sport-activity/po-starosti?leto=&spol=` | za vsako starostno skupino **vsota aktivnih vsaj 1-krat tedensko** in delež »Nikoli« |

- Filtri sprejmejo kodo (`TOT`, `1`, `2` …) ali oznako (`SKUPAJ`, `Moški` …, ne glede na velike črke). Manjkajoč filter = privzeto: zadnje leto, SKUPAJ.
- Vsak odgovor vsebuje tudi `filtri` (dovoljene vrednosti za `<select>`) in `vir`.
- Neveljavna vrednost vrne **400** s sporočilom, npr.:
  `{"napaka":"Neveljavna vrednost parametra 'leto': 1999. Dovoljene: 2022 (2022), 2025 (2025)"}`

Primer (`?primerjava=leti`, skrajšano, celotni odgovori so v [example_output/opendata](example_output/opendata)):

```json
{
  "izbrano": { "leto": null, "spol": { "koda": "TOT", "oznaka": "SKUPAJ" }, "starostnaSkupina": { "koda": "TOT", "oznaka": "SKUPAJ" } },
  "letoOd": "2022",
  "letoDo": "2025",
  "podatki": [
    { "pogostost": "Enkrat na dan", "delezOd": 30.0, "delezDo": 27.0, "razlika": -3.0 },
    { "pogostost": "4 do 6-krat na teden", "delezOd": 17.0, "delezDo": 19.0, "razlika": 2.0 },
    { "pogostost": "Nikoli", "delezOd": 12.0, "delezDo": 13.0, "razlika": 1.0 }
  ],
  "aktivniOd": 83.0,
  "aktivniDo": 81.0
}
```

Delež aktivnih vsaj enkrat tedensko je torej padel z 83 % (2022) na 81 % (2025), delež tistih, ki se s športom ne ukvarjajo nikoli, pa je zrasel za 1 odstotno točko. SURS opozarja, da se nekateri seštevki zaradi zaokroževanja ne ujemajo.

## Spletna stran

`src/main/resources/static/opendata/` – `index.html` (postavitev, Chart.js prek CDN) in `app.js`. V HTML ni vgrajenih podatkov:

- ob `DOMContentLoaded` se pokličeta oba REST klica, iz odgovora se napolnijo `<select>` filtri in izrišeta grafa,
- ob spremembi leta, spola, starostne skupine ali stikala »Primerjaj leti« se podatki ponovno pridobijo in grafa posodobita s `chart.update()` – brez ponovnega nalaganja strani,
- graf 1: delež po pogostosti (pri primerjavi dva stolpca na pogostost, razlika v namigu) in številka »aktivnih vsaj 1-krat tedensko«,
- graf 2: aktivni vsaj 1-krat tedensko in »Nikoli« po starostnih skupinah.

## Koda (`src/main/java/si/um/feri/sportsync/opendata/`)

- `PxParser`, `PxFile` – razčlenjevanje PC-Axis (testirano v `PxParserTest`, brez omrežja)
- `PxLoader` – živi prenos z rezervno lokalno kopijo
- `SportActivityPodatki`, `SportActivityEntry` – preslikava tabele v zapise (leto, spol, starostna skupina, pogostost, delež)
- `SportActivityService` – filtriranje in agregacija (`SportActivityServiceTest`)
- `SportActivityController`, `SportActivityOdgovori`, `NeveljavenFilterException` – REST in JSON odgovori (`SportActivityControllerTest`)
- `OpenDataConfig` – nalaganje ob zagonu, le s profilom `opendata`

## Zagon

Aplikacija se privzeto zažene kot konzolni program naloge 1 (brez spletnega strežnika), zato ima naloga 3 lasten profil `opendata`, ki vklopi strežnik in izklopi nalogo 1. V mapi `backend/` (na Linux/macOS `./mvnw`):

```
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=opendata"
```

Nato v brskalniku odpri **http://localhost:8080/opendata/index.html**.

```
INFO ... PxLoader : Tabela 0887601S nalozena s https://pxweb.stat.si/SiStatData/Resources/PX/Databases/Data/0887601S.PX
INFO ... TomcatWebServer : Tomcat started on port 8080 (http) with context path '/'
```

Samo lokalna kopija (brez interneta): `"-Dspring-boot.run.arguments=--opendata.px-url="`. Testi: `.\mvnw.cmd test`.
