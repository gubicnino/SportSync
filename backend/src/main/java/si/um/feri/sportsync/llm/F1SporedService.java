package si.um.feri.sportsync.llm;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import si.um.feri.sportsync.llm.F1Podatki.Ekipa;
import si.um.feri.sportsync.llm.F1Podatki.RezultatDirke;
import si.um.feri.sportsync.llm.F1Podatki.Seja;
import si.um.feri.sportsync.llm.F1Podatki.Uvrstitev;
import si.um.feri.sportsync.llm.LlmOdgovorParser.NeveljavenOdgovorLlmException;
import si.um.feri.sportsync.llm.LlmOdjemalec.LlmRezultat;

/**
 * Preveri vnos, iz Jolpica-F1 pridobi seje in rezultate v oknu, sestavi prompt, od LLM pridobi
 * komentarje (ob neveljavnem JSON enkrat ponovi) in jih zdruzi z dejstvi.
 */
public class F1SporedService {

	static final Set<Integer> DOVOLJENA_OKNA = Set.of(3, 7, 14);
	static final int NAJVEC_ZNAKOV_OPOMBE = 200;
	static final int PRVA_SEZONA = 1950;
	static final String BREZ_DOGODKOV =
			"V izbranem obdobju ni nobene izbrane seje F1. Poskusite z drugim datumom ali večjim oknom.";

	private static final Logger log = LoggerFactory.getLogger(F1SporedService.class);
	private static final int NAJVEC_POSKUSOV_LLM = 2;
	private static final int PRIVZETO_OKNO = 7;
	private static final Pattern ID_EKIPE = Pattern.compile("[a-z0-9_]{1,50}");

	private final F1Podatki podatki;
	private final LlmOdjemalec llm;
	private final Clock ura;

	public F1SporedService(F1Podatki podatki, LlmOdjemalec llm, Clock ura) {
		this.podatki = podatki;
		this.llm = llm;
		this.ura = ura;
	}

	public List<Ekipa> ekipe(int sezona) {
		preveriSezono(sezona);
		return podatki.ekipe(sezona);
	}

	public F1SporedOdgovor spored(SporedZahtevek zahtevek) {
		Vnos vnos = preveri(zahtevek);
		Ekipa ekipa = poisciEkipo(vnos);
		Map<Integer, List<RezultatDirke>> rezultati = rezultatiPoSezonah(vnos);
		List<DogodekSporeda> dogodki = dogodki(vnos, rezultati);
		List<String> dirkaci = dirkaci(vnos, rezultati.getOrDefault(vnos.datum().getYear(), List.of()));
		String pas = vnos.casovniPas().getId();
		if (dogodki.isEmpty()) {
			return new F1SporedOdgovor(ekipa.ime(), dirkaci, vnos.odDatuma(), vnos.doDatuma(), pas,
					BREZ_DOGODKOV, List.of(), null, null);
		}
		String prompt = PromptBuilder.uporabniski(new PromptBuilder.Kontekst(ekipa.ime(), dirkaci, vnos.datum(),
				vnos.odDatuma(), vnos.doDatuma(), LocalDate.now(ura.withZone(vnos.casovniPas())),
				vnos.casovniPas(), vnos.opomba(), dogodki));
		Komentirano komentirano = komentiraj(PromptBuilder.sistemski(), prompt);
		return new F1SporedOdgovor(ekipa.ime(), dirkaci, vnos.odDatuma(), vnos.doDatuma(), pas,
				komentirano.odgovor().povzetek(), zdruzi(dogodki, komentirano.odgovor().dogodki()),
				komentirano.model(), prompt);
	}

	// ---------------------------------------------------------------- preverjanje vnosa

	private Vnos preveri(SporedZahtevek z) {
		if (z == null) {
			throw new NeveljavenZahtevekException("Manjka telo zahtevka.");
		}
		String ekipaId = z.ekipaId() == null ? "" : z.ekipaId().strip().toLowerCase(Locale.ROOT);
		if (!ID_EKIPE.matcher(ekipaId).matches()) {
			throw new NeveljavenZahtevekException("Izberite ekipo (neveljaven 'ekipaId').");
		}
		if (z.datum() == null) {
			throw new NeveljavenZahtevekException("Manjka datum.");
		}
		preveriSezono(z.datum().getYear());
		int okno = z.okno() == null ? PRIVZETO_OKNO : z.okno();
		if (!DOVOLJENA_OKNA.contains(okno)) {
			throw new NeveljavenZahtevekException("Okno mora biti 3, 7 ali 14 dni, ne " + okno + ".");
		}
		return new Vnos(ekipaId, z.datum(), okno, casovniPas(z.casovniPas()), seje(z.seje()), opomba(z.opomba()));
	}

	private void preveriSezono(int sezona) {
		int zadnja = LocalDate.now(ura).getYear() + 1;
		if (sezona < PRVA_SEZONA || sezona > zadnja) {
			throw new NeveljavenZahtevekException("Sezona mora biti med " + PRVA_SEZONA + " in " + zadnja + ".");
		}
	}

	private static ZoneId casovniPas(String pas) {
		if (pas == null || pas.isBlank()) {
			return ZoneOffset.UTC;
		}
		try {
			return ZoneId.of(pas.strip());
		} catch (DateTimeException e) {
			throw new NeveljavenZahtevekException("Neznan casovni pas: " + pas);
		}
	}

	private static Set<TipSeje> seje(List<String> imena) {
		if (imena == null || imena.isEmpty()) {
			return EnumSet.allOf(TipSeje.class);
		}
		Set<TipSeje> izbrane = EnumSet.noneOf(TipSeje.class);
		for (String ime : imena) {
			izbrane.add(TipSeje.izImena(ime).orElseThrow(
					() -> new NeveljavenZahtevekException("Neznana vrsta seje: " + ime)));
		}
		return izbrane;
	}

	/** Presledki in prelomi vrstic se strnejo, da opomba ne more razbiti oblike prompta. */
	private static String opomba(String opomba) {
		String ociscena = opomba == null ? "" : opomba.replaceAll("\\s+", " ").replace('"', '\'').strip();
		if (ociscena.length() > NAJVEC_ZNAKOV_OPOMBE) {
			throw new NeveljavenZahtevekException("Opomba je predolga (najvec " + NAJVEC_ZNAKOV_OPOMBE + " znakov).");
		}
		return ociscena;
	}

	// ---------------------------------------------------------------- dejstva z Jolpica-F1

	private Ekipa poisciEkipo(Vnos vnos) {
		int sezona = vnos.datum().getYear();
		return podatki.ekipe(sezona).stream()
				.filter(e -> e.id().equals(vnos.ekipaId()))
				.findFirst()
				.orElseThrow(() -> new NeveljavenZahtevekException(
						"Ekipa '" + vnos.ekipaId() + "' v sezoni " + sezona + " ni nastopala."));
	}

	/** Rezultati za vsako sezono v oknu (prihodnje sezone se preskocijo, ker rezultatov se ni). */
	private Map<Integer, List<RezultatDirke>> rezultatiPoSezonah(Vnos vnos) {
		int letos = LocalDate.now(ura).getYear();
		Map<Integer, List<RezultatDirke>> rezultati = new LinkedHashMap<>();
		for (int sezona : vnos.sezone()) {
			if (sezona <= letos) {
				rezultati.put(sezona, podatki.rezultati(sezona, vnos.ekipaId()));
			}
		}
		return rezultati;
	}

	private List<DogodekSporeda> dogodki(Vnos vnos, Map<Integer, List<RezultatDirke>> rezultati) {
		Instant zdaj = ura.instant();
		List<Seja> seje = new ArrayList<>();
		vnos.sezone().forEach(sezona -> seje.addAll(podatki.koledar(sezona)));
		seje.sort(Comparator.comparing(Seja::zacetek));

		List<DogodekSporeda> dogodki = new ArrayList<>();
		for (Seja s : seje) {
			LocalDate dan = s.zacetek().atZone(s.casZnan() ? vnos.casovniPas() : ZoneOffset.UTC).toLocalDate();
			if (dan.isBefore(vnos.odDatuma()) || dan.isAfter(vnos.doDatuma()) || !vnos.seje().contains(s.tip())) {
				continue;
			}
			boolean koncano = s.zacetek().isBefore(zdaj);
			String rezultat = s.tip() == TipSeje.DIRKA && koncano ? opisRezultata(rezultati, s) : null;
			dogodki.add(new DogodekSporeda("E" + (dogodki.size() + 1), s.sezona(), s.round(), s.dirka(), s.proga(),
					s.drzava(), s.tip(), s.tip().oznaka(), s.zacetek(),
					PromptBuilder.lokalniCas(s.zacetek(), vnos.casovniPas(), s.casZnan()),
					koncano ? DogodekSporeda.KONCANO : DogodekSporeda.PRIHAJA, rezultat, null, null, null));
		}
		return List.copyOf(dogodki);
	}

	private static String opisRezultata(Map<Integer, List<RezultatDirke>> rezultati, Seja s) {
		return rezultati.getOrDefault(s.sezona(), List.of()).stream()
				.filter(r -> r.round() == s.round() && !r.uvrstitve().isEmpty())
				.map(RezultatDirke::opis)
				.findFirst()
				.orElse(null);
	}

	/** Postava z zadnje dirke v sezoni; ce je se ni, prijavljeni dirkaci (lahko tudi rezervni). */
	private List<String> dirkaci(Vnos vnos, List<RezultatDirke> rezultatiSezone) {
		return rezultatiSezone.stream()
				.max(Comparator.comparingInt(RezultatDirke::round))
				.map(r -> r.uvrstitve().stream().map(Uvrstitev::dirkac).distinct().toList())
				.orElseGet(() -> podatki.dirkaci(vnos.datum().getYear(), vnos.ekipaId()));
	}

	// ---------------------------------------------------------------- LLM

	private Komentirano komentiraj(String sistemski, String uporabniski) {
		NeveljavenOdgovorLlmException zadnjaNapaka = null;
		for (int poskus = 1; poskus <= NAJVEC_POSKUSOV_LLM; poskus++) {
			LlmRezultat rezultat = llm.poslji(sistemski, uporabniski);
			try {
				return new Komentirano(LlmOdgovorParser.razcleni(rezultat.vsebina()), rezultat.model());
			} catch (NeveljavenOdgovorLlmException e) {
				log.warn("Poskus {}: model {} je vrnil neveljaven odgovor: {}", poskus, rezultat.model(), e.getMessage());
				zadnjaNapaka = e;
			}
		}
		throw new ZunanjaStoritevException("Model po " + NAJVEC_POSKUSOV_LLM + " poskusih ni vrnil veljavnega JSON ("
				+ zadnjaNapaka.getMessage() + ")", zadnjaNapaka);
	}

	/** Komentarji z neznanim id-jem se zavrzejo; dogodek brez komentarja ostane brez njega. */
	private static List<DogodekSporeda> zdruzi(List<DogodekSporeda> dogodki, List<LlmKomentarDogodka> komentarji) {
		Map<String, LlmKomentarDogodka> poId = komentarji.stream()
				.collect(Collectors.toMap(LlmKomentarDogodka::id, Function.identity(), (prvi, drugi) -> prvi));
		return dogodki.stream()
				.map(d -> poId.containsKey(d.id()) ? d.zKomentarjem(poId.get(d.id())) : d)
				.toList();
	}

	private record Komentirano(LlmSporedOdgovor odgovor, String model) {
	}

	private record Vnos(String ekipaId, LocalDate datum, int okno, ZoneId casovniPas, Set<TipSeje> seje, String opomba) {

		LocalDate odDatuma() {
			return datum.minusDays(okno);
		}

		LocalDate doDatuma() {
			return datum.plusDays(okno);
		}

		/** Okno lahko sega cez novo leto, takrat sta sezoni dve. */
		List<Integer> sezone() {
			List<Integer> sezone = new ArrayList<>();
			for (int s = Math.max(PRVA_SEZONA, odDatuma().getYear()); s <= doDatuma().getYear(); s++) {
				sezone.add(s);
			}
			return sezone;
		}
	}
}
