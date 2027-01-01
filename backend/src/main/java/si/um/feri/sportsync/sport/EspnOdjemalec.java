package si.um.feri.sportsync.sport;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import si.um.feri.sportsync.xmljson.model.Dogodek;
import si.um.feri.sportsync.xmljson.model.Ekipa;
import si.um.feri.sportsync.xmljson.model.EventStatus;
import si.um.feri.sportsync.xmljson.model.EventType;
import si.um.feri.sportsync.xmljson.model.Sport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * REST adapter (JSON) za nogomet in NBA: javni ESPN scoreboard, ki ne potrebuje kljuca. En klic vrne
 * vse tekme tekmovanja v mesecu. Odgovor pretvori v skupna zapisa {@link Ekipa} in {@link Dogodek}.
 */
@Component
@Profile("web")
public class EspnOdjemalec {

	/** Tekmovanja, ki jih spremljamo. Novo tekmovanje se doda z eno vrstico. */
	public enum Liga {
		PREMIER_LEAGUE("soccer/eng.1", "Premier League", Sport.FOOTBALL, "espn-fb:"),
		LA_LIGA("soccer/esp.1", "La Liga", Sport.FOOTBALL, "espn-fb:"),
		BUNDESLIGA("soccer/ger.1", "Bundesliga", Sport.FOOTBALL, "espn-fb:"),
		SERIE_A("soccer/ita.1", "Serie A", Sport.FOOTBALL, "espn-fb:"),
		NBA("basketball/nba", "NBA", Sport.BASKETBALL, "espn-nba:");

		final String pot;
		final String ime;
		final Sport sport;
		final String predponaEkipe;

		Liga(String pot, String ime, Sport sport, String predponaEkipe) {
			this.pot = pot;
			this.ime = ime;
			this.sport = sport;
			this.predponaEkipe = predponaEkipe;
		}

		public String ime() {
			return ime;
		}
	}

	public record Tekme(List<Ekipa> ekipe, List<Dogodek> dogodki) {
	}

	static final String PREDPONA_DOGODKA = "espn:";
	private static final DateTimeFormatter MESEC = DateTimeFormatter.ofPattern("yyyyMM");
	private static final int REDNI_DEL = 2;

	private final RestClient http;
	private final JsonMapper json = JsonMapper.builder().build();

	public EspnOdjemalec(@Value("${espn.url:https://site.api.espn.com/apis/site/v2/sports}") String url) {
		var tovarna = new SimpleClientHttpRequestFactory();
		tovarna.setConnectTimeout(Duration.ofSeconds(10));
		tovarna.setReadTimeout(Duration.ofSeconds(20));
		this.http = RestClient.builder().baseUrl(url).requestFactory(tovarna)
				// privzeti "Java/..." streznik zavrne s 403, zato se predstavimo z imenom aplikacije
				.defaultHeader("User-Agent", "SportSync/1.0 (student project)")
				.build();
	}

	public Tekme tekme(Liga liga, YearMonth mesec) {
		String telo = http.get()
				.uri("/" + liga.pot + "/scoreboard?limit=500&dates=" + mesec.format(MESEC))
				.retrieve().body(String.class);
		return razcleni(liga, json.readTree(telo));
	}

	static Tekme razcleni(Liga liga, JsonNode koren) {
		Map<String, Ekipa> ekipe = new LinkedHashMap<>();
		List<Dogodek> dogodki = new ArrayList<>();
		for (JsonNode e : koren.path("events")) {
			// pri NBA izpusti pripravljalne tekme in tekme zvezd; nogomet tega podatka nima
			if (liga == Liga.NBA && e.path("season").path("type").asInt(REDNI_DEL) < REDNI_DEL) {
				continue;
			}
			JsonNode tekma = e.path("competitions").path(0);
			JsonNode domaci = null;
			JsonNode gostje = null;
			for (JsonNode t : tekma.path("competitors")) {
				if (t.path("homeAway").asString("").equals("home")) {
					domaci = t;
				} else {
					gostje = t;
				}
			}
			if (domaci == null || gostje == null) {
				continue;
			}
			Ekipa d = ekipa(liga, domaci.path("team"));
			Ekipa g = ekipa(liga, gostje.path("team"));
			ekipe.put(d.id(), d);
			ekipe.put(g.id(), g);
			EventStatus status = status(e.path("status").path("type"));
			boolean imaRezultat = status == EventStatus.FINISHED || status == EventStatus.LIVE;
			OffsetDateTime cas = OffsetDateTime.parse(e.path("date").asString("")).withOffsetSameInstant(ZoneOffset.UTC);
			LocalDate datum = cas.toLocalDate();
			LocalTime ura = cas.toLocalTime();
			dogodki.add(new Dogodek(PREDPONA_DOGODKA + e.path("id").asString(""), liga.sport, EventType.MATCH, liga.ime,
					null, datum, ura, tekma.path("venue").path("fullName").asString(null), status, d.id(), g.id(),
					imaRezultat ? tocke(domaci) : null, imaRezultat ? tocke(gostje) : null, null));
		}
		return new Tekme(List.copyOf(ekipe.values()), dogodki);
	}

	private static Ekipa ekipa(Liga liga, JsonNode t) {
		return new Ekipa(liga.predponaEkipe + t.path("id").asString(""), liga.sport, t.path("displayName").asString(""),
				t.path("abbreviation").asString(null), liga.ime, t.path("location").asString(null), null,
				t.path("logo").asString(null));
	}

	private static Integer tocke(JsonNode tekmovalec) {
		String t = tekmovalec.path("score").asString("");
		return t.matches("\\d+") ? Integer.valueOf(t) : null;
	}

	private static EventStatus status(JsonNode tip) {
		String ime = tip.path("name").asString("");
		if (ime.contains("POSTPONED") || ime.contains("DELAYED")) {
			return EventStatus.POSTPONED;
		}
		if (ime.contains("CANCEL") || ime.contains("ABANDONED")) {
			return EventStatus.CANCELLED;
		}
		return switch (tip.path("state").asString("")) {
			case "in" -> EventStatus.LIVE;
			case "post" -> EventStatus.FINISHED;
			default -> EventStatus.SCHEDULED;
		};
	}
}
