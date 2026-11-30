namespace SportSync.PipeServer;

/// <summary>
/// Domenska logika streznika: iz seznama tekem izracuna lestvico tekmovanja in statistiko ene ekipe.
/// Nogomet se razvrsca po tockah, gol razliki in danih golih; kosarka (brez remijev) po odstotku zmag
/// in razliki kosev. Neodigrane, odpovedane in nepopolne tekme se ne upostevajo, ampak se vrnejo kot
/// izpuscene z razlogom.
/// </summary>
public static class Izracun
{
    private const string Zmaga = "Z";
    private const string Remi = "R";
    private const string Poraz = "P";

    public static Lestvica IzracunajLestvico(LestvicaZahtevek z)
    {
        string sport = Sport(z.Sport);
        var pravila = z.Pravila ?? new PravilaDto();
        if (pravila.TockeZmaga < pravila.TockeRemi || pravila.TockeRemi < pravila.TockePoraz)
        {
            throw new ZahtevekException("Pravila tock morajo biti zmaga >= remi >= poraz.");
        }
        if (pravila.DolzinaForme is < 1 or > 20)
        {
            throw new ZahtevekException("Dolzina forme mora biti med 1 in 20.");
        }

        var tekme = z.Tekme ?? throw new ZahtevekException("Manjka seznam 'tekme'.");
        var (odigrane, izpuscene) = Razvrsti(tekme);

        // vse ekipe, ki nastopajo (tudi tiste brez odigrane tekme, da so na lestvici z 0)
        var ekipe = new Dictionary<string, EkipaDto>();
        foreach (var t in tekme)
        {
            if (t.Domaci is not null) ekipe.TryAdd(t.Domaci.Id, t.Domaci);
            if (t.Gostje is not null) ekipe.TryAdd(t.Gostje.Id, t.Gostje);
        }

        var vrstice = ekipe.Values.Select(e => VrsticaZa(e, odigrane, pravila, sport)).ToList();
        bool kosarka = sport == "BASKETBALL";
        var urejene = kosarka
            ? vrstice.OrderByDescending(v => v.OdstotekZmag).ThenByDescending(v => v.Razlika).ThenByDescending(v => v.Dani)
            : vrstice.OrderByDescending(v => v.Tocke).ThenByDescending(v => v.Razlika).ThenByDescending(v => v.Dani);
        var lestvica = urejene.ThenBy(v => v.Ekipa.Ime, StringComparer.Ordinal)
            .Select((v, i) => v with { Mesto = i + 1 })
            .ToList();

        return new Lestvica(
            z.Tekmovanje ?? "",
            sport,
            kosarka ? "odstotek zmag, razlika kosev, dani kosi" : "tocke, gol razlika, dani goli",
            lestvica,
            Povzetek(odigrane, izpuscene.Count, kosarka),
            izpuscene);
    }

    public static StatistikaEkipe IzracunajStatistiko(StatistikaZahtevek z)
    {
        string sport = Sport(z.Sport);
        if (string.IsNullOrWhiteSpace(z.EkipaId))
        {
            throw new ZahtevekException("Manjka 'ekipaId'.");
        }
        var tekme = z.Tekme ?? throw new ZahtevekException("Manjka seznam 'tekme'.");
        var (odigrane, _) = Razvrsti(tekme);

        var ekipa = tekme.Select(t => t.Domaci?.Id == z.EkipaId ? t.Domaci : t.Gostje?.Id == z.EkipaId ? t.Gostje : null)
            .FirstOrDefault(e => e is not null)
            ?? throw new ZahtevekException($"Ekipa '{z.EkipaId}' ne nastopa v nobeni poslani tekmi.");

        var njene = odigrane.Where(t => t.Domaci!.Id == ekipa.Id || t.Gostje!.Id == ekipa.Id)
            .OrderBy(t => t.Datum, StringComparer.Ordinal)
            .Select(t => VidikEkipe(t, ekipa.Id))
            .ToList();

        // najdaljsi niz zmag in trenutni niz (od zadnje tekme nazaj)
        int najdaljsi = 0, tekoci = 0;
        foreach (var t in njene)
        {
            tekoci = t.Izid == Zmaga ? tekoci + 1 : 0;
            najdaljsi = Math.Max(najdaljsi, tekoci);
        }
        Niz? trenutni = null;
        if (njene.Count > 0)
        {
            string zadnji = njene[^1].Izid;
            int dolzina = njene.AsEnumerable().Reverse().TakeWhile(t => t.Izid == zadnji).Count();
            trenutni = new Niz(zadnji, dolzina);
        }

        var naslednja = tekme
            .Where(t => t.Status == "SCHEDULED" && t.Domaci is not null && t.Gostje is not null
                        && (t.Domaci.Id == ekipa.Id || t.Gostje.Id == ekipa.Id))
            .OrderBy(t => t.Datum, StringComparer.Ordinal)
            .Select(t => new NaslednjaTekma(t.Id, t.Datum ?? "",
                t.Domaci!.Id == ekipa.Id ? t.Gostje!.Ime : t.Domaci.Ime, t.Domaci.Id == ekipa.Id))
            .FirstOrDefault();

        return new StatistikaEkipe(
            ekipa,
            sport,
            Del(njene),
            Del(njene.Where(t => t.Doma)),
            Del(njene.Where(t => !t.Doma)),
            najdaljsi,
            trenutni,
            sport == "FOOTBALL" ? njene.Count(t => t.Prejeti == 0) : null,
            njene.OrderByDescending(t => t.Dani - t.Prejeti).ThenByDescending(t => t.Dani)
                .Select(t => t.Javno).FirstOrDefault(),
            njene.AsEnumerable().Reverse().Take(5).Select(t => t.Javno).ToList(),
            naslednja);
    }

    private sealed record Vidik(TekmaEkipe Javno, bool Doma, int Dani, int Prejeti, string Izid);

    private static Vidik VidikEkipe(TekmaDto t, string ekipaId)
    {
        bool doma = t.Domaci!.Id == ekipaId;
        int dani = doma ? t.RezultatDomaci!.Value : t.RezultatGostje!.Value;
        int prejeti = doma ? t.RezultatGostje!.Value : t.RezultatDomaci!.Value;
        string izid = dani > prejeti ? Zmaga : dani == prejeti ? Remi : Poraz;
        string nasprotnik = doma ? t.Gostje!.Ime : t.Domaci.Ime;
        return new Vidik(new TekmaEkipe(t.Id, t.Datum ?? "", nasprotnik, doma, $"{dani}:{prejeti}", izid),
            doma, dani, prejeti, izid);
    }

    private static DelStatistike Del(IEnumerable<Vidik> tekme)
    {
        var s = tekme.ToList();
        int zmage = s.Count(t => t.Izid == Zmaga);
        return new DelStatistike(s.Count, zmage, s.Count(t => t.Izid == Remi), s.Count(t => t.Izid == Poraz),
            s.Sum(t => t.Dani), s.Sum(t => t.Prejeti), Odstotek(zmage, s.Count));
    }

    private static VrsticaLestvice VrsticaZa(EkipaDto e, List<TekmaDto> odigrane, PravilaDto pravila, string sport)
    {
        var njene = odigrane.Where(t => t.Domaci!.Id == e.Id || t.Gostje!.Id == e.Id)
            .OrderBy(t => t.Datum, StringComparer.Ordinal)
            .Select(t => VidikEkipe(t, e.Id))
            .ToList();
        int zmage = njene.Count(t => t.Izid == Zmaga);
        int remiji = njene.Count(t => t.Izid == Remi);
        int porazi = njene.Count(t => t.Izid == Poraz);
        int dani = njene.Sum(t => t.Dani);
        int prejeti = njene.Sum(t => t.Prejeti);
        int tocke = sport == "BASKETBALL"
            ? zmage
            : zmage * pravila.TockeZmaga + remiji * pravila.TockeRemi + porazi * pravila.TockePoraz;
        // forma: zadnjih N izidov, najnovejsi zadnji
        var forma = njene.Skip(Math.Max(0, njene.Count - pravila.DolzinaForme)).Select(t => t.Izid).ToList();
        return new VrsticaLestvice(0, e, njene.Count, zmage, remiji, porazi, dani, prejeti, dani - prejeti, tocke,
            Odstotek(zmage, njene.Count), Povprecje(dani, njene.Count), Povprecje(prejeti, njene.Count), forma);
    }

    private static PovzetekTekmovanja Povzetek(List<TekmaDto> odigrane, int neodigrane, bool kosarka)
    {
        int n = odigrane.Count;
        int domaci = odigrane.Count(t => t.RezultatDomaci > t.RezultatGostje);
        int remiji = odigrane.Count(t => t.RezultatDomaci == t.RezultatGostje);
        int skupaj = odigrane.Sum(t => t.RezultatDomaci!.Value + t.RezultatGostje!.Value);

        IzjemnaTekma? najvecjaZmaga = odigrane
            .Where(t => t.RezultatDomaci != t.RezultatGostje)
            .OrderByDescending(t => Math.Abs(t.RezultatDomaci!.Value - t.RezultatGostje!.Value))
            .ThenBy(t => t.Datum, StringComparer.Ordinal)
            .Select(t => new IzjemnaTekma(t.Id, t.Datum ?? "", Opis(t),
                Math.Abs(t.RezultatDomaci!.Value - t.RezultatGostje!.Value)))
            .FirstOrDefault();
        IzjemnaTekma? najvecTock = odigrane
            .OrderByDescending(t => t.RezultatDomaci!.Value + t.RezultatGostje!.Value)
            .ThenBy(t => t.Datum, StringComparer.Ordinal)
            .Select(t => new IzjemnaTekma(t.Id, t.Datum ?? "", Opis(t), t.RezultatDomaci!.Value + t.RezultatGostje!.Value))
            .FirstOrDefault();

        return new PovzetekTekmovanja(n, neodigrane, skupaj, Povprecje(skupaj, n),
            Odstotek(domaci, n), kosarka ? 0 : Odstotek(remiji, n), Odstotek(n - domaci - remiji, n),
            najvecjaZmaga, najvecTock);
    }

    /// <summary>Loci tekme z veljavnim rezultatom od ostalih (z razlogom, zakaj niso upostevane).</summary>
    private static (List<TekmaDto> Odigrane, List<IzpuscenaTekma> Izpuscene) Razvrsti(List<TekmaDto> tekme)
    {
        var odigrane = new List<TekmaDto>();
        var izpuscene = new List<IzpuscenaTekma>();
        var videni = new HashSet<string>();
        foreach (var t in tekme)
        {
            if (string.IsNullOrWhiteSpace(t.Id))
            {
                throw new ZahtevekException("Vsaka tekma mora imeti 'id'.");
            }
            if (!videni.Add(t.Id))
            {
                izpuscene.Add(new IzpuscenaTekma(t.Id, "podvojen ID"));
                continue;
            }
            if (t.Domaci is null || t.Gostje is null)
            {
                izpuscene.Add(new IzpuscenaTekma(t.Id, "manjka ekipa"));
                continue;
            }
            if (t.Domaci.Id == t.Gostje.Id)
            {
                throw new ZahtevekException($"Tekma {t.Id}: ekipa ne more igrati sama s sabo.");
            }
            if (t.Status != "FINISHED")
            {
                izpuscene.Add(new IzpuscenaTekma(t.Id, "status " + (t.Status ?? "neznan")));
                continue;
            }
            if (t.RezultatDomaci is null || t.RezultatGostje is null)
            {
                izpuscene.Add(new IzpuscenaTekma(t.Id, "koncana, a brez rezultata"));
                continue;
            }
            if (t.RezultatDomaci < 0 || t.RezultatGostje < 0)
            {
                throw new ZahtevekException($"Tekma {t.Id}: rezultat ne more biti negativen.");
            }
            odigrane.Add(t);
        }
        return (odigrane, izpuscene);
    }

    private static string Sport(string? sport) => sport switch
    {
        "FOOTBALL" or "BASKETBALL" => sport,
        null or "" => throw new ZahtevekException("Manjka 'sport' (FOOTBALL ali BASKETBALL)."),
        _ => throw new ZahtevekException($"Sport '{sport}' ni podprt; lestvica obstaja le za FOOTBALL in BASKETBALL."),
    };

    private static string Opis(TekmaDto t) =>
        $"{t.Domaci!.KratkoIme ?? t.Domaci.Ime} {t.RezultatDomaci}:{t.RezultatGostje} {t.Gostje!.KratkoIme ?? t.Gostje.Ime}";

    private static double Odstotek(int del, int celota) => celota == 0 ? 0 : Math.Round(100.0 * del / celota, 1);

    private static double Povprecje(int vsota, int n) => n == 0 ? 0 : Math.Round((double)vsota / n, 2);
}
