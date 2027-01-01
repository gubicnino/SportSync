package si.um.feri.sportsync.opendata;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import si.um.feri.sportsync.opendata.SportActivityEntry.Kategorija;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.AktivnostStarosti;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.DelezPogostosti;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.Filtri;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.Izbrano;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.PoStarosti;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.Porazdelitev;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.Primerjava;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.PrimerjavaPogostosti;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.Vir;

/**
 * Filtriranje in agregacija podatkov o sportni aktivnosti. Podatki so nalozeni enkrat (ob zagonu)
 * in hranjeni v spominu. Manjkajoce vrednosti ({@code null}) so izpuscene iz vsot.
 */
public class SportActivityService {

	/** Kode pogostosti od "Dvakrat ali veckrat na dan" do "1 do 3-krat na teden". */
	static final Set<String> VSAJ_ENKRAT_TEDENSKO = Set.of("1", "2", "3", "4");
	static final String KODA_NIKOLI = "6";
	static final String KODA_SKUPAJ = "TOT";
	static final String OPSI_URL = "https://podatki.gov.si/dataset/surs0887601s";

	private volatile SportActivityPodatki podatki;
	private volatile Map<List<String>, Double> delezi;

	public SportActivityService(SportActivityPodatki podatki) {
		osvezi(podatki);
	}

	/** Zamenja tabelo z novejso (naloga 6: periodicno osvezevanje). */
	public final void osvezi(SportActivityPodatki novi) {
		Map<List<String>, Double> noviDelezi = new HashMap<>();
		for (SportActivityEntry z : novi.zapisi()) {
			if (z.delez() != null) {
				noviDelezi.put(kljuc(z.leto(), z.spol(), z.starostnaSkupina(), z.pogostost()), z.delez());
			}
		}
		delezi = noviDelezi;
		podatki = novi;
	}

	/** Privzeto: zadnje leto, oba spola skupaj, vse starostne skupine skupaj. */
	public Porazdelitev porazdelitev(String leto, String spol, String starost) {
		Kategorija l = izberi("leto", podatki.leta(), leto, zadnje(podatki.leta()));
		Kategorija s = izberi("spol", podatki.spoli(), spol, skupaj(podatki.spoli()));
		Kategorija a = izberi("starost", podatki.starostneSkupine(), starost, skupaj(podatki.starostneSkupine()));

		List<DelezPogostosti> rezultat = podatki.pogostosti().stream()
				.map(p -> new DelezPogostosti(p.oznaka(), delez(l, s, a, p)))
				.toList();
		return new Porazdelitev(new Izbrano(l, s, a), rezultat, vsotaAktivnih(l, s, a), filtri(), vir());
	}

	/** Za vsako pogostost razlika v odstotnih tockah med prvim in zadnjim letom v viru. */
	public Primerjava primerjavaLet(String spol, String starost) {
		Kategorija s = izberi("spol", podatki.spoli(), spol, skupaj(podatki.spoli()));
		Kategorija a = izberi("starost", podatki.starostneSkupine(), starost, skupaj(podatki.starostneSkupine()));
		Kategorija od = podatki.leta().get(0);
		Kategorija dO = zadnje(podatki.leta());

		List<PrimerjavaPogostosti> rezultat = new ArrayList<>();
		for (Kategorija p : podatki.pogostosti()) {
			Double delezOd = delez(od, s, a, p);
			Double delezDo = delez(dO, s, a, p);
			rezultat.add(new PrimerjavaPogostosti(p.oznaka(), delezOd, delezDo, razlika(delezOd, delezDo)));
		}
		return new Primerjava(new Izbrano(null, s, a), od.oznaka(), dO.oznaka(), List.copyOf(rezultat),
				vsotaAktivnih(od, s, a), vsotaAktivnih(dO, s, a), filtri(), vir());
	}

	/** Agregacija po starostnih skupinah (brez skupne kategorije SKUPAJ). */
	public PoStarosti poStarosti(String leto, String spol) {
		Kategorija l = izberi("leto", podatki.leta(), leto, zadnje(podatki.leta()));
		Kategorija s = izberi("spol", podatki.spoli(), spol, skupaj(podatki.spoli()));
		Kategorija nikoli = podatki.pogostosti().stream()
				.filter(p -> p.koda().equals(KODA_NIKOLI))
				.findFirst()
				.orElse(null);

		List<AktivnostStarosti> rezultat = podatki.starostneSkupine().stream()
				.filter(a -> !a.koda().equals(KODA_SKUPAJ))
				.map(a -> new AktivnostStarosti(a.oznaka(), vsotaAktivnih(l, s, a),
						nikoli == null ? null : delez(l, s, a, nikoli)))
				.toList();
		return new PoStarosti(new Izbrano(l, s, null), rezultat, filtri(), vir());
	}

	private Double vsotaAktivnih(Kategorija leto, Kategorija spol, Kategorija starost) {
		List<Double> vrednosti = podatki.pogostosti().stream()
				.filter(p -> VSAJ_ENKRAT_TEDENSKO.contains(p.koda()))
				.map(p -> delez(leto, spol, starost, p))
				.filter(Objects::nonNull)
				.toList();
		return vrednosti.isEmpty() ? null : vrednosti.stream().mapToDouble(Double::doubleValue).sum();
	}

	private Double delez(Kategorija leto, Kategorija spol, Kategorija starost, Kategorija pogostost) {
		return delezi.get(kljuc(leto, spol, starost, pogostost));
	}

	private static Double razlika(Double od, Double dO) {
		return od == null || dO == null ? null : dO - od;
	}

	/** Parameter se ujema s kodo ({@code TOT}, {@code 1} ...) ali oznako ({@code SKUPAJ}, {@code Moški} ...). */
	private static Kategorija izberi(String ime, List<Kategorija> kategorije, String vrednost, Kategorija privzeta) {
		if (vrednost == null || vrednost.isBlank()) {
			return privzeta;
		}
		String iskana = vrednost.strip();
		return kategorije.stream()
				.filter(k -> k.koda().equalsIgnoreCase(iskana) || k.oznaka().equalsIgnoreCase(iskana))
				.findFirst()
				.orElseThrow(() -> new NeveljavenFilterException("Neveljavna vrednost parametra '" + ime + "': "
						+ iskana + ". Dovoljene: " + kategorije.stream()
								.map(k -> k.koda() + " (" + k.oznaka() + ")")
								.collect(Collectors.joining(", "))));
	}

	private static Kategorija skupaj(List<Kategorija> kategorije) {
		return kategorije.stream().filter(k -> k.koda().equals(KODA_SKUPAJ)).findFirst().orElse(kategorije.get(0));
	}

	private static Kategorija zadnje(List<Kategorija> kategorije) {
		return kategorije.get(kategorije.size() - 1);
	}

	private static List<String> kljuc(Kategorija leto, Kategorija spol, Kategorija starost, Kategorija pogostost) {
		return List.of(leto.koda(), spol.koda(), starost.koda(), pogostost.koda());
	}

	private Filtri filtri() {
		return new Filtri(podatki.leta(), podatki.spoli(), podatki.starostneSkupine());
	}

	private Vir vir() {
		return new Vir(podatki.naslov(), "Statistični urad RS (SURS), SiStat tabela 0887601S", OPSI_URL,
				"CC BY 4.0", podatki.nalozeno(),
				podatki.posodobljeno() == null ? null : podatki.posodobljeno().toString());
	}
}
