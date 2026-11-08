package si.um.feri.sportsync.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import si.um.feri.sportsync.llm.F1Podatki.RezultatDirke;
import si.um.feri.sportsync.llm.F1Podatki.Seja;

class JolpicaParserTest {

	private static final String KOLEDAR = """
			{"MRData": {"RaceTable": {"season": "2026", "Races": [
			  {"season": "2026", "round": "2", "raceName": "Chinese Grand Prix",
			   "Circuit": {"circuitName": "Shanghai International Circuit", "Location": {"country": "China"}},
			   "date": "2026-03-15", "time": "07:00:00Z",
			   "FirstPractice": {"date": "2026-03-13", "time": "03:30:00Z"},
			   "Qualifying": {"date": "2026-03-14", "time": "07:00:00Z"},
			   "Sprint": {"date": "2026-03-14", "time": "03:00:00Z"},
			   "SprintQualifying": {"date": "2026-03-13", "time": "07:30:00Z"}}
			]}}}
			""";

	@Test
	void koledar_vseSejeUrejenePoCasu() {
		List<Seja> seje = JolpicaParser.koledar(KOLEDAR);

		assertThat(seje).extracting(Seja::tip).containsExactly(
				TipSeje.TRENING_1, TipSeje.SPRINT_KVALIFIKACIJE, TipSeje.SPRINT, TipSeje.KVALIFIKACIJE, TipSeje.DIRKA);
		Seja dirka = seje.get(4);
		assertThat(dirka.sezona()).isEqualTo(2026);
		assertThat(dirka.round()).isEqualTo(2);
		assertThat(dirka.dirka()).isEqualTo("Chinese Grand Prix");
		assertThat(dirka.proga()).isEqualTo("Shanghai International Circuit");
		assertThat(dirka.drzava()).isEqualTo("China");
		assertThat(dirka.zacetek()).isEqualTo(Instant.parse("2026-03-15T07:00:00Z"));
		assertThat(dirka.casZnan()).isTrue();
	}

	@Test
	void koledar_brezUre_polnocUtcInCasNiZnan() {
		String json = """
				{"MRData": {"RaceTable": {"Races": [{"season": "1950", "round": "1", "raceName": "British Grand Prix",
				  "Circuit": {"circuitName": "Silverstone Circuit", "Location": {"country": "UK"}}, "date": "1950-05-13"}]}}}
				""";

		Seja seja = JolpicaParser.koledar(json).get(0);

		assertThat(seja.tip()).isEqualTo(TipSeje.DIRKA);
		assertThat(seja.zacetek()).isEqualTo(Instant.parse("1950-05-13T00:00:00Z"));
		assertThat(seja.casZnan()).isFalse();
	}

	@Test
	void rezultati_uvrstitveInOpis() {
		String json = """
				{"MRData": {"RaceTable": {"Races": [{"season": "2026", "round": "1", "Results": [
				  {"positionText": "3", "points": "15", "status": "Finished", "Driver": {"familyName": "Leclerc"}},
				  {"positionText": "R", "points": "0", "status": "Engine", "Driver": {"familyName": "Hamilton"}}
				]}]}}}
				""";

		List<RezultatDirke> rezultati = JolpicaParser.rezultati(json);

		assertThat(rezultati).hasSize(1);
		assertThat(rezultati.get(0).opis()).isEqualTo("Leclerc P3 (15 t.), Hamilton odstop (Engine) (0 t.)");
	}

	@Test
	void ekipeInDirkaci() {
		String ekipe = """
				{"MRData": {"ConstructorTable": {"Constructors": [{"constructorId": "ferrari", "name": "Ferrari"}]}}}
				""";
		String dirkaci = """
				{"MRData": {"DriverTable": {"Drivers": [{"familyName": "Hamilton"}, {"familyName": "Leclerc"}]}}}
				""";

		assertThat(JolpicaParser.ekipe(ekipe)).containsExactly(new F1Podatki.Ekipa("ferrari", "Ferrari"));
		assertThat(JolpicaParser.dirkaci(dirkaci)).containsExactly("Hamilton", "Leclerc");
	}

	@Test
	void neveljavenOdgovor_vrzeNapakoZunanjeStoritve() {
		assertThatThrownBy(() -> JolpicaParser.koledar("<html>napaka</html>"))
				.isInstanceOf(ZunanjaStoritevException.class);
		assertThatThrownBy(() -> JolpicaParser.koledar("{\"drugo\": 1}"))
				.isInstanceOf(ZunanjaStoritevException.class)
				.hasMessageContaining("MRData");
	}
}
