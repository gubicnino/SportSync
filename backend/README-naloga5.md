# Naloga 5: gRPC – SportSync

Uporabnik na spletni strani izbere šport in ekipo, nato pa dogodke naloži naenkrat ali jih spremlja **v živo**, ko jih strežnik pošilja enega za drugim. Podatki potujejo prek **gRPC** in so serializirani s **protocol buffers**. Vir so dogodki in ekipe iz naloge 1 ([data/dogodki.xml](data/dogodki.xml), [data/ekipe.xml](data/ekipe.xml)), ki se naložijo enkrat ob zagonu.

## Arhitektura

Brskalnik ne zna klicati gRPC neposredno (za to bi potreboval gRPC-Web in proxy, npr. Envoy). Zato vmes stoji tanek REST most, ki je **gRPC odjemalec**: vsak HTTP zahtevek prevede v gRPC klic prek generiranega nastavka (stub), protobuf odgovor pa vrne kot JSON. Tok `PretokDogodkov` posreduje naprej kot Server-Sent Events.

```mermaid
sequenceDiagram
    actor U as Uporabnik
    participant S as Stran (grpc/index.html)
    participant M as GrpcMostController<br/>(gRPC odjemalec, :8080)
    participant G as SportSyncGrpcService<br/>(gRPC strežnik, :9090)

    S->>M: GET /api/grpc/ekipe?sport=FOOTBALL
    M->>G: SeznamEkip(EkipeZahtevek)
    G-->>M: EkipeOdgovor (protobuf)
    U->>S: »Pretok v živo«
    S->>M: GET /api/grpc/pretok (EventSource)
    M->>G: PretokDogodkov(PretokZahtevek)
    loop za vsak dogodek
        G-->>M: Dogodek (stream)
        M-->>S: SSE event: dogodek
    end
    G-->>M: onCompleted
    M-->>S: SSE event: konec
```

## Protokol – [src/main/proto/sportsync.proto](src/main/proto/sportsync.proto)

Ena storitev, `SportSyncStoritev`, s štirimi RPC klici:

| RPC | Tip | Zahtevek → odgovor | Na strani |
|---|---|---|---|
| `SeznamEkip` | preprost | `EkipeZahtevek` → `EkipeOdgovor` | izbirni seznam ekip ob spremembi športa |
| `IsciDogodke` | preprost | `DogodkiZahtevek` → `DogodkiOdgovor` | gumb »Naloži dogodke« |
| `PodrobnostiDogodka` | preprost | `DogodekZahtevek` → `Dogodek` | klik na kartico dogodka (`NOT_FOUND`, če ga ni) |
| `PretokDogodkov` | **server-side streaming** | `PretokZahtevek` → `stream Dogodek` | gumb »Pretok v živo«, kartice se dodajajo sproti |

Podatkovna tipa sta `Dogodek` in `Ekipa` (gnezdena v `Dogodek` kot `domaci` in `gostje`), poleg njiju pa še enum `Sport`. Za vsak klic obstaja svoje sporočilo zahtevka in odgovora.

Java razrede in nastavke ob `mvnw compile` iz datoteke .proto generira `protobuf-maven-plugin` (v `target/generated-sources/protobuf/`). Generirana koda ni v repozitoriju.

## Koda (`src/main/java/si/um/feri/sportsync/grpc/`)

| Razred | Vloga |
|---|---|
| `SportSyncGrpcService` | implementacija storitve (razširi generirani `SportSyncStoritevImplBase`); tok pošilja dogodke po datumu, s premorom `zamik_ms` (privzeto 600 ms) in se ustavi, če odjemalec prekine |
| `ProtoMapper` | pretvorba zapisov iz naloge 1 v protobuf sporočila |
| `GrpcConfig` | ob zagonu zažene gRPC strežnik na `grpc.port` ter ustvari kanal in nastavka (blokirajoč in asinhron) |
| `GrpcMostController` | REST most `/api/grpc/**` za brskalnik; gRPC statuse preslika v HTTP (`NOT_FOUND` → 404, `INVALID_ARGUMENT` → 400) |

REST most:

| Endpoint | gRPC klic |
|---|---|
| `GET /api/grpc/ekipe?sport=` | `SeznamEkip` |
| `GET /api/grpc/dogodki?sport=&ekipa=` | `IsciDogodke` (vrne tudi velikost protobuf odgovora v bajtih in trajanje klica) |
| `GET /api/grpc/dogodki/{id}` | `PodrobnostiDogodka` |
| `GET /api/grpc/pretok?sport=&ekipa=&zamikMs=` | `PretokDogodkov` → `text/event-stream` |

`sport` je `FOOTBALL`, `F1` ali `BASKETBALL`. Če ga izpustiš, dobiš vse športe.

## Zagon

```powershell
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=grpc"
```

Nato v brskalniku odpri http://localhost:8080/grpc/index.html. Če je port 8080 zaseden, dodaj `"-Dspring-boot.run.arguments=--server.port=8085"`.

gRPC strežnik posluša na `localhost:9090` brez TLS, zato ga lahko kličeš tudi neposredno, npr. z [grpcurl](https://github.com/fullstorydev/grpcurl):

```powershell
grpcurl -plaintext -import-path src/main/proto -proto sportsync.proto -d '{"sport":"F1"}' localhost:9090 sportsync.SportSyncStoritev/PretokDogodkov
```
