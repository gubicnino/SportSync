# Naloga 4: Podatki iz LLM – F1 spored s komentarjem modela

Uporabnik izbere **F1 ekipo**, **približen datum**, **okno** (± 3/7/14 dni), **vrste sej** in po želji vpiše **opombo**. Brskalnik doda še **časovni pas**. Aplikacija iz tega in iz dejanskih podatkov **dinamično sestavi prompt**, ga pošlje brezplačnemu modelu na **OpenRouterju** in dobi **JSON**. Odgovor deserializira v Java razred `LlmSporedOdgovor` in ga prikaže kot kartice dogodkov.

## Zakaj LLM ne dobi vprašanja »kaj vozi Ferrari 20. 11.?«

Brezplačni modeli imajo zastarelo znanje in si razpored ali rezultate izmislijo. Zato velja delitev dela:

| Kaj | Od kod |
|---|---|
| ekipe, dirkači, datumi in ure sej, rezultati | **Jolpica-F1** (brez ključa) – preverjeni podatki |
| povzetek, predogled ali povzetek dogodka, pomembnost 1–5, nasvet za ogled | **LLM** prek OpenRouterja |

Model dobi dejstva v promptu in navodilo, naj si ničesar ne izmišljuje. Ure in rezultate na strani vedno prikaže backend iz Jolpice, ne iz besedila modela.

## Potek

```mermaid
sequenceDiagram
    actor U as Uporabnik
    participant S as Stran (llm/index.html)
    participant B as F1SporedService
    participant J as Jolpica-F1
    participant O as OpenRouter (:free model)

    S->>B: GET /api/llm/f1/ekipe?sezona=2026
    B->>J: /2026/constructors/
    U->>S: ekipa, datum, okno, seje, opomba (+ časovni pas brskalnika)
    S->>B: POST /api/llm/f1/spored
    B->>J: koledar sezone, rezultati ekipe
    B->>B: filtriraj seje v oknu, določi status, sestavi prompt
    B->>O: chat/completions + response_format json_schema
    O-->>B: JSON (povzetek, dogodki[id, pomembnost, komentar, nasvet])
    B->>B: Jackson → LlmSporedOdgovor, preveri, združi z dejstvi
    B-->>S: F1SporedOdgovor
```

## Dinamičen prompt

**Sistemski prompt** vsebuje stalna pravila (slovenščina, uporabi samo podana dejstva, pomembnost 1–5, en stavek nasveta) in JSON shemo. **Uporabniški prompt** se ob vsakem zahtevku sestavi v `PromptBuilder` iz vnosa in podatkov z Jolpice. Primer za Ferrari, 15. 11. 2026, ± 7 dni, Europe/Ljubljana (enaki podatki kot v `F1SporedServiceTest`):

```
Navijam za ekipo Ferrari (dirkači: Leclerc, Hamilton).
Moj časovni pas je Europe/Ljubljana, danes je tor. 10. 11. 2026.
Zanima me obdobje od 8. 11. 2026 do 22. 11. 2026 (okoli 15. 11. 2026).
Moja želja glede vsebine: "sem nov gledalec F1"

Dogodki v tem obdobju (preverjeni podatki, ure so v mojem lokalnem času):
- [E1] Brazilian Grand Prix, Interlagos (Brazil) | Dirka | ned. 8. 11. 2026 ob 18:00 | končano | rezultat ekipe: Leclerc P3 (15 t.), Hamilton odstop (Collision) (0 t.)
- [E2] Las Vegas Grand Prix, Las Vegas Strip (USA) | Kvalifikacije | sob. 21. 11. 2026 ob 05:00 | prihaja
- [E3] Las Vegas Grand Prix, Las Vegas Strip (USA) | Dirka | ned. 22. 11. 2026 ob 05:00 | prihaja

Za vsak dogodek vrni komentar, pomembnost in nasvet, na koncu pa kratek skupni povzetek obdobja za navijača ekipe Ferrari.
```