package si.um.feri.sportsync.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import si.um.feri.sportsync.llm.LlmTestniPodatki.LazenLlm;
import si.um.feri.sportsync.llm.LlmTestniPodatki.LazniPodatki;

class F1SporedServiceTest {

	private LazniPodatki podatki;

	@BeforeEach
	void pripravi() {
		podatki = new LazniPodatki();
	}

	private F1SporedService storitev(LazenLlm llm) {
		return new F1SporedService(podatki, llm, LlmTestniPodatki.URA);
	}

	private static SporedZahtevek zahtevek(String datum, Integer okno, List<String> seje, String opomba) {
		return new SporedZahtevek("ferrari", LocalDate.parse(datum), okno, "Europe/Ljubljana", seje, opomba);
	}

	@Test
	void spored_zdruziDejstvaJolpiceInKomentarjeLlm() {
		LazenLlm llm = new LazenLlm(LlmTestniPodatki.VELJAVEN_ODGOVOR);

		F1SporedOdgovor odgovor = storitev(llm).spored(zahtevek("2026-11-15", 7, null, null));

		assertThat(odgovor.ekipa()).isEqualTo("Ferrari");
		assertThat(odgovor.dirkaci()).containsExactly("Leclerc", "Hamilton");
		assertThat(odgovor.odDatuma()).isEqualTo(LocalDate.parse("2026-11-08"));
		assertThat(odgovor.doDatuma()).isEqualTo(LocalDate.parse("2026-11-22"));
		assertThat(odgovor.povzetek()).isEqualTo("Ferrari po Braziliji lovi drugo mesto.");
		assertThat(odgovor.model()).isEqualTo("testni/model:free");
		// kvalifikacije v Braziliji (7. 11.) so izven okna
		assertThat(odgovor.dogodki()).extracting(DogodekSporeda::id).containsExactly("E1", "E2", "E3");

		DogodekSporeda brazilija = odgovor.dogodki().get(0);
		assertThat(brazilija.tip()).isEqualTo(TipSeje.DIRKA);
		assertThat(brazilija.status()).isEqualTo(DogodekSporeda.KONCANO);
		assertThat(brazilija.rezultat()).isEqualTo("Leclerc P3 (15 t.), Hamilton odstop (Collision) (0 t.)");
		assertThat(brazilija.zacetekLokalno()).contains("8. 11. 2026 ob 18:00");
		assertThat(brazilija.pomembnost()).isEqualTo(4);
		assertThat(brazilija.komentar()).isEqualTo("Leclerc je bil tretji.");

		DogodekSporeda kvalifikacijeVegas = odgovor.dogodki().get(1);
		assertThat(kvalifikacijeVegas.status()).isEqualTo(DogodekSporeda.PRIHAJA);
		assertThat(kvalifikacijeVegas.rezultat()).isNull();
		assertThat(kvalifikacijeVegas.komentar()).as("LLM zanj ni vrnil komentarja").isNull();

		assertThat(odgovor.dogodki().get(2).nasvet()).isEqualTo("Nastavite budilko.");
	}

	@Test
	void prompt_jeSestavljenIzVnosaUporabnikaInPodatkov() {
		LazenLlm llm = new LazenLlm(LlmTestniPodatki.VELJAVEN_ODGOVOR);

		F1SporedOdgovor odgovor = storitev(llm).spored(zahtevek("2026-11-15", 7, null, "sem nov gledalec\nF1"));

		String prompt = llm.poslaniPrompti.get(0);
		assertThat(odgovor.prompt()).isEqualTo(prompt);
		assertThat(prompt)
				.contains("Navijam za ekipo Ferrari (dirkači: Leclerc, Hamilton)")
				.contains("Europe/Ljubljana")
				.contains("od 8. 11. 2026 do 22. 11. 2026 (okoli 15. 11. 2026)")
				.contains("\"sem nov gledalec F1\"")
				.contains("ure so v mojem lokalnem času")
				.contains("[E1] Brazilian Grand Prix, Interlagos (Brazil) | Dirka | ned. 8. 11. 2026 ob 18:00")
				.contains("rezultat ekipe: Leclerc P3 (15 t.)")
				.contains("[E3] Las Vegas Grand Prix")
				.doesNotContain("[E4]");
	}

	@Test
	void izbraneSeje_filtrirajoDogodke() {
		LazenLlm llm = new LazenLlm(LlmTestniPodatki.VELJAVEN_ODGOVOR);

		F1SporedOdgovor odgovor = storitev(llm).spored(zahtevek("2026-11-15", 7, List.of("dirka"), null));

		assertThat(odgovor.dogodki()).extracting(DogodekSporeda::tip).containsOnly(TipSeje.DIRKA);
		assertThat(odgovor.dogodki()).hasSize(2);
	}

	@Test
	void neveljavenJson_seEnkratPonovi() {
		LazenLlm llm = new LazenLlm("Nisem prepričan.", LlmTestniPodatki.VELJAVEN_ODGOVOR);

		F1SporedOdgovor odgovor = storitev(llm).spored(zahtevek("2026-11-15", 7, null, null));

		assertThat(llm.poslaniPrompti).hasSize(2);
		assertThat(odgovor.povzetek()).isNotBlank();
	}

	@Test
	void dvakratNeveljavenJson_napakaZunanjeStoritve() {
		LazenLlm llm = new LazenLlm("ni json", "{\"dogodki\": []}");

		assertThatThrownBy(() -> storitev(llm).spored(zahtevek("2026-11-15", 7, null, null)))
				.isInstanceOf(ZunanjaStoritevException.class)
				.hasMessageContaining("2 poskusih");
	}

	@Test
	void brezDogodkovVOknu_llmSeNeKlice() {
		LazenLlm llm = new LazenLlm();

		F1SporedOdgovor odgovor = storitev(llm).spored(zahtevek("2026-07-01", 3, null, null));

		assertThat(odgovor.dogodki()).isEmpty();
		assertThat(odgovor.povzetek()).isEqualTo(F1SporedService.BREZ_DOGODKOV);
		assertThat(odgovor.prompt()).isNull();
		assertThat(llm.poslaniPrompti).isEmpty();
	}

	@Test
	void neveljavenVnos_vrzeNeveljavenZahtevek() {
		F1SporedService s = storitev(new LazenLlm());

		assertThatThrownBy(() -> s.spored(zahtevek("2026-11-15", 5, null, null))).hasMessageContaining("Okno");
		assertThatThrownBy(() -> s.spored(zahtevek("1900-01-01", 7, null, null))).hasMessageContaining("Sezona");
		assertThatThrownBy(() -> s.spored(zahtevek("2026-11-15", 7, List.of("TEK"), null))).hasMessageContaining("TEK");
		assertThatThrownBy(() -> s.spored(zahtevek("2026-11-15", 7, null, "x".repeat(201)))).hasMessageContaining("predolga");
		assertThatThrownBy(() -> s.spored(new SporedZahtevek("../admin", LocalDate.parse("2026-11-15"), 7, null, null, null)))
				.isInstanceOf(NeveljavenZahtevekException.class);
		assertThatThrownBy(() -> s.spored(new SporedZahtevek("ferrari", LocalDate.parse("2026-11-15"), 7, "Mars/Olymp", null, null)))
				.hasMessageContaining("Mars/Olymp");
		assertThatThrownBy(() -> s.spored(new SporedZahtevek("williams", LocalDate.parse("2026-11-15"), 7, null, null, null)))
				.isInstanceOf(NeveljavenZahtevekException.class)
				.hasMessageContaining("williams");
	}

	@Test
	void ekipe_preveriSezono() {
		F1SporedService s = storitev(new LazenLlm());

		assertThat(s.ekipe(2026)).hasSize(2);
		assertThatThrownBy(() -> s.ekipe(2030)).isInstanceOf(NeveljavenZahtevekException.class);
	}
}
