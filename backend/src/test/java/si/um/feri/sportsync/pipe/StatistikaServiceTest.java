package si.um.feri.sportsync.pipe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

class StatistikaServiceTest {

	private PipeOdjemalec odjemalec;

	@AfterEach
	void zapri() {
		if (odjemalec != null) {
			odjemalec.close();
		}
	}

	private StatistikaService storitev(LazniStreznik streznik) {
		odjemalec = new PipeOdjemalec(streznik, Duration.ofMillis(2000), 2, Duration.ofMillis(5));
		return new StatistikaService(odjemalec, "test", Path.of("data"), "rezultati-sezona.xml");
	}

	private static LazniStreznik odmev() {
		// vrne poslane tekme, da lahko preverimo, kaj je odjemalec poslal
		return new LazniStreznik(z -> LazniStreznik.odgovor(z, "LESTVICA", z.path("podatki")));
	}

	@Test
	void lestvicaPosljeVseTekmeTekmovanjaZEkipami() {
		var streznik = odmev();

		var r = storitev(streznik).lestvica("Premier League");

		JsonNode zahtevek = streznik.prejeti.get(0);
		assertThat(zahtevek.path("tip").asString()).isEqualTo("IZRACUNAJ_LESTVICO");
		JsonNode p = zahtevek.path("podatki");
		assertThat(p.path("sport").asString()).isEqualTo("FOOTBALL");
		assertThat(p.path("pravila").path("tockeZmaga").asInt()).isEqualTo(3);
		// 4 iz dogodki.xml + 12 iz rezultati-sezona.xml
		assertThat(p.path("tekme")).hasSize(16);
		JsonNode prva = p.path("tekme").get(0);
		assertThat(prva.path("domaci").path("ime").asString()).isEqualTo("Arsenal");
		assertThat(prva.path("rezultatDomaci").asInt()).isEqualTo(2);
		assertThat(prva.path("status").asString()).isEqualTo("FINISHED");
		assertThat(r.izPredpomnilnika()).isFalse();
		assertThat(r.meritve()).containsKeys("poskusov", "trajanjeStreznikaMs", "poslanihB", "prejetihB");
	}

	@Test
	void statistikaEkipeVkljuciTekmeVsehTekmovanj() {
		var streznik = odmev();

		storitev(streznik).statistikaEkipe("fd:57");

		JsonNode p = streznik.prejeti.get(0).path("podatki");
		assertThat(p.path("ekipaId").asString()).isEqualTo("fd:57");
		boolean imaLigoPrvakov = false;
		for (JsonNode t : p.path("tekme")) {
			assertThat(t.path("domaci").path("id").asString() + t.path("gostje").path("id").asString()).contains("fd:57");
			imaLigoPrvakov |= t.path("id").asString().equals("fd:551200");
		}
		assertThat(imaLigoPrvakov).isTrue();
	}

	@Test
	void obIzpaduStreznikaVrneZadnjiZnaniRezultat() {
		var streznik = odmev();
		var storitev = storitev(streznik);
		storitev.lestvica("NBA");

		streznik.ugasnjen = true;
		var r = storitev.lestvica("NBA");

		assertThat(r.izPredpomnilnika()).isTrue();
		assertThat(r.opozorilo()).contains("ni dosegljiv");
		assertThat(r.podatki().path("sport").asString()).isEqualTo("BASKETBALL");
	}

	@Test
	void brezPrejsnjegaRezultataIzpadVrzeIzjemo() {
		var streznik = odmev();
		streznik.ugasnjen = true;

		assertThatThrownBy(() -> storitev(streznik).lestvica("NBA")).isInstanceOf(CevException.Nedosegljiva.class);
	}

	@Test
	void stanjeNeVrzeIzjemeKoStreznikNeTece() {
		var streznik = odmev();
		streznik.ugasnjen = true;

		var s = storitev(streznik).stanje();

		assertThat(s).containsEntry("povezan", false).containsKey("napaka");
		assertThat(streznik.poskusovPovezave.get()).isEqualTo(1);
	}

	@Test
	void tekmovanjaVsebujejoSamoEkipneSporte() {
		var t = storitev(odmev()).tekmovanja();

		assertThat(t).extracting(m -> m.get("ime"))
				.contains("Premier League", "NBA", "Champions League")
				.doesNotContain("Formula 1 2026");
	}

	@Test
	void neznanoTekmovanje() {
		assertThatThrownBy(() -> storitev(odmev()).lestvica("Serie Z")).isInstanceOf(IllegalArgumentException.class);
	}
}
