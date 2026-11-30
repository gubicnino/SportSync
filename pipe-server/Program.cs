using System.Diagnostics;
using System.IO.Pipes;
using System.Text.Json;
using System.Text.Json.Nodes;
using SportSync.PipeServer;

// Naloga 7: SportSync Stats Engine – strezniski proces, ki poslusa na poimenovani cevi.
// Zagon:  dotnet run --project pipe-server -- [--ime sportsync-stats] [--instance 4] [--zamik-ms 0]
//   --ime       ime cevi (Windows: \\.\pipe\<ime>, Linux/macOS: /tmp/CoreFxPipe_<ime>)
//   --instance  najvec hkrati povezanih odjemalcev
//   --zamik-ms  umeten zamik pred vsakim odgovorom (za prikaz casovne omejitve na odjemalcu)

var nastavitve = Nastavitve.Preberi(args);
using var ustavi = new CancellationTokenSource();
Console.CancelKeyPress += (_, e) =>
{
    e.Cancel = true;
    ustavi.Cancel();
};

var streznik = new Streznik(nastavitve);
Dnevnik.Info($"SportSync Stats Engine poslusa na cevi '{nastavitve.Ime}' " +
             $"({(OperatingSystem.IsWindows() ? @"\\.\pipe\" + nastavitve.Ime : "/tmp/CoreFxPipe_" + nastavitve.Ime)}), " +
             $"instanc: {nastavitve.Instance}, zamik: {nastavitve.ZamikMs} ms. Ustavi s Ctrl+C.");

// vsaka instanca cevi je svoja zanka: caka na odjemalca, ga postreze in znova caka
var zanke = Enumerable.Range(1, nastavitve.Instance).Select(i => streznik.ZankaAsync(i, ustavi.Token)).ToArray();
await Task.WhenAll(zanke);
Dnevnik.Info($"Streznik ustavljen. Obdelanih zahtevkov: {streznik.SteviloZahtevkov}.");

sealed record Nastavitve(string Ime, int Instance, int ZamikMs)
{
    public static Nastavitve Preberi(string[] args)
    {
        string ime = "sportsync-stats";
        int instance = 4, zamik = 0;
        for (int i = 0; i < args.Length - 1; i++)
        {
            switch (args[i])
            {
                case "--ime": ime = args[++i]; break;
                case "--instance": instance = Math.Clamp(int.Parse(args[++i]), 1, 64); break;
                case "--zamik-ms": zamik = Math.Max(0, int.Parse(args[++i])); break;
            }
        }
        return new Nastavitve(ime, instance, zamik);
    }
}

sealed class Streznik(Nastavitve nastavitve)
{
    private readonly DateTimeOffset zagon = DateTimeOffset.UtcNow;
    private long steviloZahtevkov;
    private long steviloOdjemalcev;

    public long SteviloZahtevkov => Interlocked.Read(ref steviloZahtevkov);

    public async Task ZankaAsync(int instanca, CancellationToken ct)
    {
        while (!ct.IsCancellationRequested)
        {
            NamedPipeServerStream? cev = null;
            try
            {
                cev = new NamedPipeServerStream(nastavitve.Ime, PipeDirection.InOut, nastavitve.Instance,
                    PipeTransmissionMode.Byte, PipeOptions.Asynchronous);
                await cev.WaitForConnectionAsync(ct);
                long st = Interlocked.Increment(ref steviloOdjemalcev);
                Dnevnik.Info($"[odjemalec #{st}] povezan (instanca {instanca})");
                await PostreziAsync(cev, st, ct);
                Dnevnik.Info($"[odjemalec #{st}] odklopljen");
            }
            catch (OperationCanceledException)
            {
                break;
            }
            catch (IOException e)
            {
                // odjemalec je prekinil sredi pisanja ipd. – streznik tece naprej
                Dnevnik.Opozorilo($"[instanca {instanca}] V/I napaka: {e.Message}");
            }
            catch (Exception e)
            {
                Dnevnik.Napaka($"[instanca {instanca}] nepricakovana napaka: {e}");
                await Task.Delay(500, CancellationToken.None);
            }
            finally
            {
                if (cev is not null)
                {
                    await cev.DisposeAsync();
                }
            }
        }
    }

    /// <summary>En odjemalec lahko na isti povezavi poslje vec zahtevkov zapored.</summary>
    private async Task PostreziAsync(NamedPipeServerStream cev, long odjemalec, CancellationToken ct)
    {
        while (cev.IsConnected && !ct.IsCancellationRequested)
        {
            JsonObject? zahtevek;
            try
            {
                zahtevek = await Protokol.PreberiAsync(cev, ct);
            }
            catch (ProtokolException e)
            {
                // po krsitvi okvirja ne vemo vec, kje se zacne naslednje sporocilo, zato povezavo zapremo
                Dnevnik.Opozorilo($"[odjemalec #{odjemalec}] krsitev protokola: {e.Message}");
                await Protokol.PisiAsync(cev, Napaka(null, "PROTOKOL", e.Message), ct);
                return;
            }
            if (zahtevek is null)
            {
                return;
            }

            var ura = Stopwatch.StartNew();
            var odgovor = Obdelaj(zahtevek, out string tip, out string opis);
            if (nastavitve.ZamikMs > 0)
            {
                await Task.Delay(nastavitve.ZamikMs, ct);
            }
            odgovor["trajanjeMs"] = Math.Round(ura.Elapsed.TotalMilliseconds, 2);
            await Protokol.PisiAsync(cev, odgovor, ct);
            Interlocked.Increment(ref steviloZahtevkov);
            Dnevnik.Info($"[odjemalec #{odjemalec}] {tip} {opis} -> {odgovor["tip"]} ({ura.Elapsed.TotalMilliseconds:0.0} ms)");
        }
    }

    private JsonObject Obdelaj(JsonObject zahtevek, out string tip, out string opis)
    {
        string? id = KotNiz(zahtevek["id"]);
        tip = KotNiz(zahtevek["tip"]) ?? "(brez tipa)";
        opis = "";
        try
        {
            var podatki = zahtevek["podatki"];
            switch (tip)
            {
                case "PING":
                    return Odgovor(id, "PONG", new JsonObject
                    {
                        ["streznik"] = "SportSync Stats Engine",
                        ["verzija"] = typeof(Streznik).Assembly.GetName().Version?.ToString(3),
                        ["runtime"] = Environment.Version.ToString(),
                        ["proces"] = Environment.ProcessId,
                        ["zagnanOd"] = zagon.ToString("O"),
                        ["obdelanihZahtevkov"] = SteviloZahtevkov,
                        ["instanc"] = nastavitve.Instance,
                    });
                case "IZRACUNAJ_LESTVICO":
                {
                    var z = Deserializiraj<LestvicaZahtevek>(podatki);
                    opis = $"'{z.Tekmovanje}' ({z.Tekme?.Count ?? 0} tekem)";
                    return Odgovor(id, "LESTVICA", JsonSerializer.SerializeToNode(Izracun.IzracunajLestvico(z), Protokol.Json));
                }
                case "STATISTIKA_EKIPE":
                {
                    var z = Deserializiraj<StatistikaZahtevek>(podatki);
                    opis = $"'{z.EkipaId}' ({z.Tekme?.Count ?? 0} tekem)";
                    return Odgovor(id, "STATISTIKA", JsonSerializer.SerializeToNode(Izracun.IzracunajStatistiko(z), Protokol.Json));
                }
                default:
                    return Napaka(id, "NEZNAN_TIP",
                        $"Neznan tip sporocila '{tip}'. Podprti: PING, IZRACUNAJ_LESTVICO, STATISTIKA_EKIPE.");
            }
        }
        catch (ZahtevekException e)
        {
            return Napaka(id, "NEVELJAVEN_ZAHTEVEK", e.Message);
        }
        catch (Exception e) when (e is JsonException or InvalidOperationException or FormatException)
        {
            return Napaka(id, "NEVELJAVEN_ZAHTEVEK", "Podatki zahtevka niso pravilne oblike: " + e.Message);
        }
    }

    private static string? KotNiz(JsonNode? vozlisce) =>
        vozlisce is JsonValue v && v.TryGetValue(out string? s) ? s : null;

    private static T Deserializiraj<T>(JsonNode? podatki) =>
        (podatki ?? throw new ZahtevekException("Manjka 'podatki'.")).Deserialize<T>(Protokol.Json)
        ?? throw new ZahtevekException("Manjka 'podatki'.");

    private static JsonObject Odgovor(string? id, string tip, JsonNode? podatki) =>
        new() { ["id"] = id, ["tip"] = tip, ["podatki"] = podatki };

    private static JsonObject Napaka(string? id, string koda, string sporocilo) =>
        new() { ["id"] = id, ["tip"] = "NAPAKA", ["koda"] = koda, ["sporocilo"] = sporocilo };
}

static class Dnevnik
{
    private static readonly Lock Zaklep = new();

    public static void Info(string s) => Izpisi(s, ConsoleColor.Gray);
    public static void Opozorilo(string s) => Izpisi(s, ConsoleColor.Yellow);
    public static void Napaka(string s) => Izpisi(s, ConsoleColor.Red);

    private static void Izpisi(string s, ConsoleColor barva)
    {
        lock (Zaklep)
        {
            Console.ForegroundColor = barva;
            Console.WriteLine($"{DateTime.Now:HH:mm:ss.fff} {s}");
            Console.ResetColor();
        }
    }
}
