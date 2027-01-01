package si.um.feri.sportsync.viri;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;
import si.um.feri.sportsync.llm.F1Podatki;
import si.um.feri.sportsync.llm.F1Podatki.Seja;
import si.um.feri.sportsync.llm.TipSeje;
import si.um.feri.sportsync.opendata.PxLoader;
import si.um.feri.sportsync.opendata.SportActivityService;
import si.um.feri.sportsync.scraper.F1Scraper;
import si.um.feri.sportsync.scraper.F2F3Scraper;
import si.um.feri.sportsync.scraper.model.Proga;
import si.um.feri.sportsync.sport.DogodekRepozitorij;
import si.um.feri.sportsync.sport.DogodkiService;
import si.um.feri.sportsync.sport.EspnOdjemalec;
import si.um.feri.sportsync.sport.EspnOdjemalec.Liga;
import si.um.feri.sportsync.xmljson.model.Dogodek;
import si.um.feri.sportsync.xmljson.model.EventStatus;
import si.um.feri.sportsync.xmljson.model.EventType;
import si.um.feri.sportsync.xmljson.model.Sport;
import tools.jackson.databind.json.JsonMapper;

/**
 * Skrbi za azurnost: vsako minuto preveri, kateremu viru je potekel interval
 * ({@code viri.<ime>.interval}), in ga v ozadju prenese znova. Ob napaki ostanejo stari podatki.
 */
@Service
@Profile("web")
public class OsvezevanjeService {

	private static final Logger log = LoggerFactory.getLogger(OsvezevanjeService.class);
	private static final Duration TRAJANJE_SEJE = Duration.ofHours(2);

	private final VirRepozitorij viri;
	private final DogodekRepozitorij dogodki;
	private final DogodkiService storitev;
	private final EspnOdjemalec espn;
	private final F1Podatki f1;
	private final PxLoader px;
	private final SportActivityService aktivnost;
	private final ApplicationEventPublisher vodilo;
	private final Map<Vir, Duration> intervali = new EnumMap<>(Vir.class);
	private final Duration ponoviPoNapaki;
	private final Set<Vir> vTeku = ConcurrentHashMap.newKeySet();
	private final ExecutorService izvajalec = Executors.newFixedThreadPool(Vir.values().length);
	private final JsonMapper json = JsonMapper.builder().build();

	public OsvezevanjeService(VirRepozitorij viri, DogodekRepozitorij dogodki, DogodkiService storitev,
			EspnOdjemalec espn, F1Podatki f1, PxLoader px, SportActivityService aktivnost,
			ApplicationEventPublisher vodilo, Environment okolje,
			@Value("${viri.ponovi-po-napaki:5m}") Duration ponoviPoNapaki) {
		this.viri = viri;
		this.dogodki = dogodki;
		this.storitev = storitev;
		this.espn = espn;
		this.f1 = f1;
		this.px = px;
		this.aktivnost = aktivnost;
		this.vodilo = vodilo;
		this.ponoviPoNapaki = ponoviPoNapaki;
		for (Vir v : Vir.values()) {
			intervali.put(v, okolje.getProperty("viri." + v.name().toLowerCase(java.util.Locale.ROOT) + ".interval",
					Duration.class, Duration.ofHours(6)));
		}
	}

	@Scheduled(initialDelay = 1_000, fixedDelay = 60_000)
	void preveri() {
		Instant zdaj = Instant.now();
		for (Vir v : Vir.values()) {
			VirEntiteta stanje = viri.findById(v).orElse(null);
			boolean potekel = stanje == null
					|| (stanje.getNapaka() != null
							? stanje.getPoskus().plus(ponoviPoNapaki).isBefore(zdaj)
							: stanje.getOsvezeno().plus(intervali.get(v)).isBefore(zdaj));
			if (potekel) {
				osvezi(v);
			}
		}
	}

	/** Zazene prenos v ozadju; vrne {@code false}, ce ta vir ze tece. */
	public boolean osvezi(Vir vir) {
		if (!vTeku.add(vir)) {
			return false;
		}
		izvajalec.execute(() -> {
			try {
				prenesi(vir);
			} finally {
				vTeku.remove(vir);
			}
		});
		return true;
	}

	public boolean jeVTeku(Vir vir) {
		return vTeku.contains(vir);
	}

	public Duration interval(Vir vir) {
		return intervali.get(vir);
	}

	@PreDestroy
	void ustavi() {
		izvajalec.shutdownNow();
	}

	private void prenesi(Vir vir) {
		VirEntiteta stanje = viri.findById(vir).orElseGet(() -> new VirEntiteta(vir));
		stanje.setPoskus(Instant.now());
		try {
			String opis = switch (vir) {
				case ESPN -> tekme();
				case JOLPICA -> formula1();
				case FORMULA1 -> scraping(stanje);
				case FORMULA23 -> formula23(stanje);
				case SURS -> surs();
				case BBC -> novice(stanje);
			};
			stanje.setOpis(opis);
			stanje.setNapaka(null);
			stanje.setOsvezeno(Instant.now());
			log.info("Vir {} osvezen: {}", vir, opis);
		} catch (Exception e) {
			String sporocilo = String.valueOf(e.getMessage());
			stanje.setNapaka(sporocilo.substring(0, Math.min(sporocilo.length(), 500)));
			log.warn("Vir {} ni osvezen: {}", vir, sporocilo);
		}
		viri.save(stanje);
		vTeku.remove(vir);
		vodilo.publishEvent(new VirOsvezen(vir, stanje.getOpis(), stanje.getNapaka()));
	}

	// ---------------------------------------------------------------- posamezni viri

	/** Prvic cela sezona (avgust-junij), potem samo prejsnji, trenutni in naslednji mesec. */
	private String tekme() {
		YearMonth danes = YearMonth.now(ZoneOffset.UTC);
		YearMonth zacetekSezone = YearMonth.of(danes.getMonthValue() >= 7 ? danes.getYear() : danes.getYear() - 1, 8);
		int vseh = 0;
		int sprememb = 0;
		for (Liga liga : Liga.values()) {
			boolean prvic = !dogodki.existsByTekmovanjeAndIdStartingWith(liga.ime(), "espn:");
			YearMonth od = prvic ? zacetekSezone : danes.minusMonths(1);
			YearMonth doMeseca = prvic ? zacetekSezone.plusMonths(10) : danes.plusMonths(1);
			// najprej vse prenesi, sele nato shrani: ob napaki se cela liga poskusi znova
			var ekipe = new ArrayList<si.um.feri.sportsync.xmljson.model.Ekipa>();
			var tekme = new ArrayList<Dogodek>();
			for (YearMonth m = od; !m.isAfter(doMeseca); m = m.plusMonths(1)) {
				var mesec = espn.tekme(liga, m);
				ekipe.addAll(mesec.ekipe());
				tekme.addAll(mesec.dogodki());
			}
			vseh += tekme.size();
			sprememb += storitev.zdruzi(ekipe, tekme);
		}
		return vseh + " tekem, " + sprememb + " sprememb";
	}

	private String formula1() {
		int letos = Year.now(ZoneOffset.UTC).getValue();
		List<Dogodek> seje = new ArrayList<>();
		for (int sezona : new int[] { letos - 1, letos }) {
			Map<Integer, String> zmagovalci = f1.zmagovalci(sezona);
			for (Seja s : f1.koledar(sezona)) {
				seje.add(dogodek(s, zmagovalci.get(s.round())));
			}
		}
		int sprememb = storitev.zdruzi(List.of(), seje);
		return seje.size() + " sej, " + sprememb + " sprememb";
	}

	private static Dogodek dogodek(Seja s, String zmagovalecDirke) {
		EventType tip = switch (s.tip()) {
			case TRENING_1, TRENING_2, TRENING_3 -> EventType.F1_PRACTICE;
			case KVALIFIKACIJE -> EventType.F1_QUALIFYING;
			case SPRINT_KVALIFIKACIJE -> EventType.F1_SPRINT_QUALIFYING;
			case SPRINT -> EventType.F1_SPRINT;
			case DIRKA -> EventType.F1_RACE;
		};
		boolean koncana = s.zacetek().plus(TRAJANJE_SEJE).isBefore(Instant.now());
		var cas = s.zacetek().atOffset(ZoneOffset.UTC);
		return new Dogodek("f1:" + s.sezona() + "-" + s.round() + "-" + s.tip(), Sport.F1, tip, "Formula 1",
				s.dirka() + " – " + s.tip().oznaka(), cas.toLocalDate(), s.casZnan() ? cas.toLocalTime() : null, s.proga(),
				koncana ? EventStatus.FINISHED : EventStatus.SCHEDULED, null, null, null, null,
				s.tip() == TipSeje.DIRKA && koncana ? zmagovalecDirke : null);
	}

	/** Scraper iz naloge 2; napredek namesto v konzolo zapise v medpomnilnik. */
	private String scraping(VirEntiteta stanje) {
		var scraper = new F1Scraper(1000, new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
		var vozniki = scraper.vozniki();
		var mostva = scraper.mostva();
		int leto = LocalDate.now(ZoneOffset.UTC).getYear();
		List<Proga> proge = List.of();
		try {
			proge = scraper.proge(leto);
		} catch (RuntimeException e) {
			log.info("Koledar {} na formula1.com se ni objavljen.", leto);
		}
		if (proge.isEmpty()) {
			proge = scraper.proge(--leto);
		}
		if (vozniki.isEmpty() || mostva.isEmpty()) {
			throw new IllegalStateException("Stran formula1.com ni vrnila voznikov ali mostev (spremenjen HTML?).");
		}
		Map<String, Object> vse = new LinkedHashMap<>();
		vse.put("vozniki", vozniki);
		vse.put("mostva", mostva);
		vse.put("proge", proge);
		vse.put("sezonaProg", leto);
		stanje.setVsebina(json.writeValueAsString(vse));
		return vozniki.size() + " voznikov, " + mostva.size() + " moštev, " + proge.size() + " prog";
	}

	private String formula23(VirEntiteta stanje) throws java.io.IOException {
		var scraper = new F2F3Scraper();
		var f2 = scraper.lestvici(2);
		var f3 = scraper.lestvici(3);
		stanje.setVsebina(json.writeValueAsString(Map.of("F2", f2, "F3", f3)));
		return "F2: " + f2.vozniki().size() + " voznikov, F3: " + f3.vozniki().size() + " voznikov";
	}

	private String surs() {
		var podatki = px.nalozi();
		aktivnost.osvezi(podatki);
		return podatki.zapisi().size() + " vrednosti, " + podatki.nalozeno();
	}

	private String novice(VirEntiteta stanje) throws java.io.IOException {
		var novice = new NoviceOdjemalec().novice();
		stanje.setVsebina(json.writeValueAsString(novice));
		return novice.size() + " novic";
	}
}
