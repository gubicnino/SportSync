package si.um.feri.sportsync.sport;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import si.um.feri.sportsync.sport.EspnOdjemalec.Liga;
import si.um.feri.sportsync.xmljson.model.EventStatus;
import tools.jackson.databind.json.JsonMapper;

class EspnOdjemalecTest {

	private static String tekma(String id, int tip, String ime, String stanje) {
		return """
				{"id":"%s","date":"2026-12-31T00:00Z","season":{"type":%d},"status":{"type":{"name":"%s","state":"%s"}},
				 "competitions":[{"venue":{"fullName":"Arena"},"competitors":[
				  {"homeAway":"home","score":"115","team":{"id":"8","displayName":"Detroit Pistons","abbreviation":"DET"}},
				  {"homeAway":"away","score":"97","team":{"id":"3","displayName":"New Orleans Pelicans","abbreviation":"NO"}}]}]}
				""".formatted(id, tip, ime, stanje);
	}

	@Test
	void pretvoriTekmeInIzpustiPripravljalne() {
		String json = "{\"events\":[" + String.join(",", tekma("1", 2, "STATUS_FINAL", "post"),
				tekma("2", 2, "STATUS_SCHEDULED", "pre"), tekma("3", 2, "STATUS_POSTPONED", "post"),
				tekma("4", 1, "STATUS_FINAL", "post")) + "]}";

		var tekme = EspnOdjemalec.razcleni(Liga.NBA, JsonMapper.builder().build().readTree(json));

		assertThat(tekme.ekipe()).extracting(e -> e.id()).containsExactly("espn-nba:8", "espn-nba:3");
		assertThat(tekme.dogodki()).extracting(d -> d.status())
				.containsExactly(EventStatus.FINISHED, EventStatus.SCHEDULED, EventStatus.POSTPONED);
		var prva = tekme.dogodki().get(0);
		assertThat(prva.datum()).isEqualTo(LocalDate.of(2026, 12, 31));
		assertThat(prva.ura()).isEqualTo(LocalTime.MIDNIGHT);
		assertThat(prva.rezultatDomaci()).isEqualTo(115);
		assertThat(tekme.dogodki().get(1).rezultatDomaci()).isNull();
	}
}
