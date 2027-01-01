package si.um.feri.sportsync.llm;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import si.um.feri.sportsync.llm.F1Podatki.Ekipa;
import si.um.feri.sportsync.llm.F1Podatki.RezultatDirke;
import si.um.feri.sportsync.llm.F1Podatki.Seja;
import si.um.feri.sportsync.llm.F1Podatki.Uvrstitev;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Pretvori JSON odgovore Jolpica-F1 (format Ergast, koren {@code MRData}) v recorde iz {@link F1Podatki}. */
final class JolpicaParser {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private JolpicaParser() {
	}

	static List<Ekipa> ekipe(String telo) {
		List<Ekipa> ekipe = new ArrayList<>();
		for (JsonNode e : koren(telo).path("ConstructorTable").path("Constructors")) {
			ekipe.add(new Ekipa(e.path("constructorId").asString(""), e.path("name").asString("")));
		}
		return List.copyOf(ekipe);
	}

	/** Vse seje vseh dirk v odgovoru, urejene po casu zacetka. */
	static List<Seja> koledar(String telo) {
		List<Seja> seje = new ArrayList<>();
		for (JsonNode dirka : koren(telo).path("RaceTable").path("Races")) {
			for (TipSeje tip : TipSeje.values()) {
				JsonNode vozlisce = tip == TipSeje.DIRKA ? dirka : dirka.path(tip.kljucJolpica());
				String datum = vozlisce.path("date").asString("");
				if (!datum.isBlank()) {
					seje.add(seja(dirka, tip, datum, vozlisce.path("time").asString("")));
				}
			}
		}
		seje.sort(Comparator.comparing(Seja::zacetek));
		return List.copyOf(seje);
	}

	static List<RezultatDirke> rezultati(String telo) {
		List<RezultatDirke> rezultati = new ArrayList<>();
		for (JsonNode dirka : koren(telo).path("RaceTable").path("Races")) {
			List<Uvrstitev> uvrstitve = new ArrayList<>();
			for (JsonNode r : dirka.path("Results")) {
				uvrstitve.add(new Uvrstitev(
						r.path("Driver").path("familyName").asString(""),
						r.path("positionText").asString(""),
						r.path("points").asString("0"),
						r.path("status").asString("")));
			}
			rezultati.add(new RezultatDirke(stevilo(dirka, "season"), stevilo(dirka, "round"), List.copyOf(uvrstitve)));
		}
		return List.copyOf(rezultati);
	}

	static List<String> dirkaci(String telo) {
		List<String> dirkaci = new ArrayList<>();
		for (JsonNode d : koren(telo).path("DriverTable").path("Drivers")) {
			dirkaci.add(d.path("familyName").asString(""));
		}
		return List.copyOf(dirkaci);
	}

	static Map<Integer, String> zmagovalci(String telo) {
		Map<Integer, String> zmagovalci = new HashMap<>();
		for (JsonNode dirka : koren(telo).path("RaceTable").path("Races")) {
			JsonNode d = dirka.path("Results").path(0).path("Driver");
			zmagovalci.put(stevilo(dirka, "round"),
					d.path("givenName").asString("") + " " + d.path("familyName").asString(""));
		}
		return zmagovalci;
	}

	private static Seja seja(JsonNode dirka, TipSeje tip, String datum, String cas) {
		JsonNode proga = dirka.path("Circuit");
		return new Seja(
				stevilo(dirka, "season"),
				stevilo(dirka, "round"),
				dirka.path("raceName").asString(""),
				proga.path("circuitName").asString(""),
				proga.path("Location").path("country").asString(""),
				tip,
				zacetek(datum, cas),
				!cas.isBlank());
	}

	/** {@code 2026-03-08} + {@code 04:00:00Z}; brez ure se vzame polnoc UTC. */
	private static Instant zacetek(String datum, String cas) {
		try {
			if (cas.isBlank()) {
				return LocalDate.parse(datum).atStartOfDay(ZoneOffset.UTC).toInstant();
			}
			return Instant.parse(datum + "T" + (cas.endsWith("Z") ? cas : cas + "Z"));
		} catch (DateTimeParseException e) {
			throw new ZunanjaStoritevException("Jolpica-F1 je vrnila neveljaven datum: " + datum + " " + cas, e);
		}
	}

	private static int stevilo(JsonNode vozlisce, String polje) {
		String vrednost = vozlisce.path(polje).asString("");
		try {
			return Integer.parseInt(vrednost);
		} catch (NumberFormatException e) {
			throw new ZunanjaStoritevException("Jolpica-F1 je vrnila neveljavno polje '" + polje + "': " + vrednost, e);
		}
	}

	private static JsonNode koren(String telo) {
		try {
			JsonNode koren = JSON.readTree(telo).path("MRData");
			if (koren.isMissingNode()) {
				throw new ZunanjaStoritevException("Odgovor Jolpica-F1 nima polja MRData.");
			}
			return koren;
		} catch (JacksonException e) {
			throw new ZunanjaStoritevException("Odgovor Jolpica-F1 ni veljaven JSON.", e);
		}
	}
}
