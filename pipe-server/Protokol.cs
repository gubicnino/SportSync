using System.Buffers.Binary;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace SportSync.PipeServer;

/// <summary>
/// Okvirjanje sporocil v cevi: vsako sporocilo je 4-bajtna dolzina (big-endian, kot Javin
/// DataOutputStream) in za njo toliko bajtov JSON v UTF-8. Cev je tok bajtov, zato brez dolzine
/// bralec ne bi vedel, kje se sporocilo konca.
/// </summary>
public static class Protokol
{
    /// <summary>Zgornja meja velikosti enega sporocila (4 MB), da napacen odjemalec ne izcrpa pomnilnika.</summary>
    public const int NajvecjaDolzina = 4 * 1024 * 1024;

    public static readonly JsonSerializerOptions Json = new(JsonSerializerDefaults.Web)
    {
        WriteIndented = false,
    };

    /// <summary>Prebere eno sporocilo; vrne <c>null</c>, ce je odjemalec zaprl povezavo pred novim sporocilom.</summary>
    public static async Task<JsonObject?> PreberiAsync(Stream tok, CancellationToken ct)
    {
        var glava = new byte[4];
        if (!await PreberiNatancnoAsync(tok, glava, ct))
        {
            return null;
        }

        int dolzina = BinaryPrimitives.ReadInt32BigEndian(glava);
        if (dolzina <= 0 || dolzina > NajvecjaDolzina)
        {
            throw new ProtokolException($"Neveljavna dolzina sporocila: {dolzina} B (dovoljeno 1 .. {NajvecjaDolzina}).");
        }

        var vsebina = new byte[dolzina];
        if (!await PreberiNatancnoAsync(tok, vsebina, ct))
        {
            throw new ProtokolException("Povezava se je prekinila sredi sporocila.");
        }

        try
        {
            return JsonNode.Parse(vsebina) as JsonObject
                ?? throw new ProtokolException("Sporocilo mora biti JSON objekt.");
        }
        catch (JsonException e)
        {
            throw new ProtokolException("Sporocilo ni veljaven JSON: " + e.Message);
        }
    }

    public static async Task PisiAsync(Stream tok, JsonObject sporocilo, CancellationToken ct)
    {
        byte[] vsebina = Encoding.UTF8.GetBytes(sporocilo.ToJsonString(Json));
        var okvir = new byte[4 + vsebina.Length];
        BinaryPrimitives.WriteInt32BigEndian(okvir, vsebina.Length);
        vsebina.CopyTo(okvir, 4);
        await tok.WriteAsync(okvir, ct);
        await tok.FlushAsync(ct);
    }

    /// <summary>Bere, dokler ni medpomnilnik poln; <c>false</c>, ce se tok konca ze pred prvim bajtom.</summary>
    private static async Task<bool> PreberiNatancnoAsync(Stream tok, byte[] medpomnilnik, CancellationToken ct)
    {
        int prebrano = 0;
        while (prebrano < medpomnilnik.Length)
        {
            int n = await tok.ReadAsync(medpomnilnik.AsMemory(prebrano), ct);
            if (n == 0)
            {
                if (prebrano == 0)
                {
                    return false;
                }
                throw new ProtokolException("Povezava se je prekinila sredi sporocila.");
            }
            prebrano += n;
        }
        return true;
    }
}

/// <summary>Krsitev protokola (okvir, JSON); strezniku ne podre, odjemalec dobi sporocilo NAPAKA.</summary>
public sealed class ProtokolException(string sporocilo) : Exception(sporocilo);

/// <summary>Vsebinsko neveljaven zahtevek (manjkajoca polja, negativen rezultat ...).</summary>
public sealed class ZahtevekException(string sporocilo) : Exception(sporocilo);
