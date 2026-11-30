namespace SportSync.PipeServer;

// Sporocila, ki jih poslje SportSync (Java). Imena polj so v JSON zapisana v camelCase.

public sealed record EkipaDto(string Id, string Ime, string? KratkoIme);

public sealed record TekmaDto(
    string Id,
    string? Datum,
    string? Status,
    EkipaDto? Domaci,
    EkipaDto? Gostje,
    int? RezultatDomaci,
    int? RezultatGostje);

public sealed record PravilaDto(int TockeZmaga = 3, int TockeRemi = 1, int TockePoraz = 0, int DolzinaForme = 5);

public sealed record LestvicaZahtevek(string? Tekmovanje, string? Sport, PravilaDto? Pravila, List<TekmaDto>? Tekme);

public sealed record StatistikaZahtevek(string? EkipaId, string? Sport, List<TekmaDto>? Tekme);

// Odgovori

public sealed record VrsticaLestvice(
    int Mesto,
    EkipaDto Ekipa,
    int Odigrane,
    int Zmage,
    int Remiji,
    int Porazi,
    int Dani,
    int Prejeti,
    int Razlika,
    int Tocke,
    double OdstotekZmag,
    double PovprecjeDani,
    double PovprecjePrejeti,
    List<string> Forma);

public sealed record IzjemnaTekma(string TekmaId, string Datum, string Opis, int Vrednost);

public sealed record PovzetekTekmovanja(
    int OdigraneTekme,
    int NeodigraneTekme,
    int SkupajTock,
    double PovprecjeNaTekmo,
    double OdstotekZmagDomacih,
    double OdstotekRemijev,
    double OdstotekZmagGostov,
    IzjemnaTekma? NajvecjaZmaga,
    IzjemnaTekma? NajvecTock);

public sealed record IzpuscenaTekma(string Id, string Razlog);

public sealed record Lestvica(
    string Tekmovanje,
    string Sport,
    string Kriterij,
    List<VrsticaLestvice> Vrstice,
    PovzetekTekmovanja Povzetek,
    List<IzpuscenaTekma> Izpuscene);

public sealed record DelStatistike(int Odigrane, int Zmage, int Remiji, int Porazi, int Dani, int Prejeti, double OdstotekZmag);

public sealed record Niz(string Izid, int Dolzina);

public sealed record TekmaEkipe(string TekmaId, string Datum, string Nasprotnik, bool Doma, string Rezultat, string Izid);

public sealed record NaslednjaTekma(string TekmaId, string Datum, string Nasprotnik, bool Doma);

public sealed record StatistikaEkipe(
    EkipaDto Ekipa,
    string Sport,
    DelStatistike Skupaj,
    DelStatistike Doma,
    DelStatistike Gosti,
    int NajdaljsiNizZmag,
    Niz? TrenutniNiz,
    int? BrezPrejetegaZadetka,
    TekmaEkipe? NajboljsaTekma,
    List<TekmaEkipe> ZadnjeTekme,
    NaslednjaTekma? NaslednjaTekma);
