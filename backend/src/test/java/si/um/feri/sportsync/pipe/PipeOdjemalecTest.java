package si.um.feri.sportsync.pipe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.node.ObjectNode;

class PipeOdjemalecTest {

	private PipeOdjemalec odjemalec;

	@AfterEach
	void zapri() {
		if (odjemalec != null) {
			odjemalec.close();
		}
	}

	private PipeOdjemalec odjemalec(LazniStreznik streznik, long rokMs, int poskusov) {
		odjemalec = new PipeOdjemalec(streznik, Duration.ofMillis(rokMs), poskusov, Duration.ofMillis(10));
		return odjemalec;
	}

	@Test
	void posljeOkvirjenJsonInPrebereOdgovor() {
		var streznik = new LazniStreznik(z -> {
			ObjectNode p = LazniStreznik.JSON.createObjectNode().put("streznik", "test");
			return LazniStreznik.odgovor(z, "PONG", p);
		});

		var o = odjemalec(streznik, 2000, 1).poslji("PING", Map.of("a", 1));

		assertThat(o.tip()).isEqualTo("PONG");
		assertThat(o.podatki().path("streznik").asString()).isEqualTo("test");
		assertThat(o.trajanjeStreznikaMs()).isEqualTo(0.42);
		assertThat(o.poskusov()).isEqualTo(1);

		var zahtevek = streznik.prejeti.get(0);
		assertThat(zahtevek.path("tip").asString()).isEqualTo("PING");
		assertThat(zahtevek.path("id").asString()).hasSize(36);
		assertThat(zahtevek.path("podatki").path("a").asInt()).isEqualTo(1);
		// dolzina v glavi = dejanska dolzina JSON v UTF-8
		int dejanska = LazniStreznik.JSON.writeValueAsString(zahtevek).getBytes(StandardCharsets.UTF_8).length;
		assertThat(streznik.prejeteDolzine.get(0)).isEqualTo(dejanska);
		assertThat(o.poslanihB()).isEqualTo(dejanska + 4);
	}

	@Test
	void napakaStreznikaPostaneIzjemaSKodo() {
		var streznik = new LazniStreznik(z -> {
			ObjectNode o = LazniStreznik.odgovor(z, "NAPAKA", null);
			o.put("koda", "NEVELJAVEN_ZAHTEVEK");
			o.put("sporocilo", "Manjka 'sport'.");
			return o;
		});

		assertThatThrownBy(() -> odjemalec(streznik, 2000, 1).poslji("IZRACUNAJ_LESTVICO", Map.of()))
				.isInstanceOfSatisfying(CevException.NapakaStreznika.class, e -> {
					assertThat(e.koda()).isEqualTo("NEVELJAVEN_ZAHTEVEK");
					assertThat(e.getMessage()).isEqualTo("Manjka 'sport'.");
				});
	}

	@Test
	void nedosegljivStreznikPoVsehPoskusih() {
		var streznik = new LazniStreznik(z -> LazniStreznik.odgovor(z, "PONG", null));
		streznik.ugasnjen = true;

		assertThatThrownBy(() -> odjemalec(streznik, 2000, 3).poslji("PING", Map.of()))
				.isInstanceOf(CevException.Nedosegljiva.class)
				.hasMessageContaining("po 3 poskusih");
		assertThat(streznik.poskusovPovezave.get()).isEqualTo(3);
	}

	@Test
	void ponovniPoskusUspeKoStreznikZazivi() {
		var streznik = new LazniStreznik(z -> LazniStreznik.odgovor(z, "PONG", null));
		streznik.zavrniPrvih = 2;

		var o = odjemalec(streznik, 2000, 4).poslji("PING", Map.of());

		assertThat(o.poskusov()).isEqualTo(3);
	}

	@Test
	void casovnaOmejitevKoStreznikNeOdgovori() {
		var streznik = new LazniStreznik(z -> null);

		long zacetek = System.nanoTime();
		assertThatThrownBy(() -> odjemalec(streznik, 300, 1).poslji("PING", Map.of()))
				.isInstanceOf(CevException.CasovnaOmejitev.class)
				.hasMessageContaining("300 ms");
		assertThat((System.nanoTime() - zacetek) / 1_000_000).isLessThan(2000);
	}

	@Test
	void odgovorZDrugimIdJeZavrnjen() {
		var streznik = new LazniStreznik(z -> {
			ObjectNode o = LazniStreznik.odgovor(z, "PONG", null);
			o.put("id", "tuj");
			return o;
		});

		assertThatThrownBy(() -> odjemalec(streznik, 2000, 1).poslji("PING", Map.of()))
				.isInstanceOfSatisfying(CevException.NapakaStreznika.class,
						e -> assertThat(e.koda()).isEqualTo("PROTOKOL"));
	}
}
