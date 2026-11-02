package si.um.feri.sportsync.opendata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import si.um.feri.sportsync.opendata.SportActivityOdgovori.AktivnostStarosti;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.DelezPogostosti;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.PoStarosti;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.Porazdelitev;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.Primerjava;
import si.um.feri.sportsync.opendata.SportActivityOdgovori.PrimerjavaPogostosti;

class SportActivityServiceTest {

	private static SportActivityService storitev;

	@BeforeAll
	static void nalozi() throws IOException {
		PxFile px = PxParser.parse(Files.readAllBytes(Path.of("data/0887601S.PX")));
		storitev = new SportActivityService(SportActivityPodatki.izPx(px, "test"));
	}

	@Test
	void porazdelitev_privzetoZadnjeLetoInSkupaj() {
		Porazdelitev rezultat = storitev.porazdelitev(null, null, null);

		assertThat(rezultat.izbrano().leto().oznaka()).isEqualTo("2025");
		assertThat(rezultat.izbrano().spol().oznaka()).isEqualTo("SKUPAJ");
		assertThat(rezultat.podatki()).extracting(DelezPogostosti::delez)
				.containsExactly(8.0, 27.0, 19.0, 27.0, 6.0, 13.0);
		assertThat(rezultat.aktivniVsajEnkratTedensko()).isEqualTo(81.0);
		assertThat(rezultat.filtri().starost()).hasSize(7);
		assertThat(rezultat.vir().posodobljeno()).isEqualTo("2026-04-16");
	}

	@Test
	void porazdelitev_filtriPoKodiAliOznaki() {
		Porazdelitev poKodi = storitev.porazdelitev("2025", "1", "TOT");
		Porazdelitev poOznaki = storitev.porazdelitev("2025", "moški", "skupaj");

		assertThat(poKodi.podatki()).extracting(DelezPogostosti::delez)
				.containsExactly(8.0, 25.0, 19.0, 27.0, 7.0, 14.0);
		assertThat(poOznaki.podatki()).isEqualTo(poKodi.podatki());
	}

	@Test
	void primerjavaLet_izracunaRazlikoVOdstotnihTockah() {
		Primerjava rezultat = storitev.primerjavaLet(null, null);

		assertThat(rezultat.letoOd()).isEqualTo("2022");
		assertThat(rezultat.letoDo()).isEqualTo("2025");
		// 2022: 8 30 17 28 6 12, 2025: 8 27 19 27 6 13
		assertThat(rezultat.podatki()).extracting(PrimerjavaPogostosti::razlika)
				.containsExactly(0.0, -3.0, 2.0, -1.0, 0.0, 1.0);
		assertThat(rezultat.aktivniOd()).isEqualTo(83.0);
		assertThat(rezultat.aktivniDo()).isEqualTo(81.0);
	}

	@Test
	void poStarosti_agregiraAktivneBrezSkupneKategorije() {
		PoStarosti rezultat = storitev.poStarosti("2025", null);

		assertThat(rezultat.podatki()).hasSize(6);
		AktivnostStarosti najmlajsi = rezultat.podatki().get(0);
		AktivnostStarosti najstarejsi = rezultat.podatki().get(5);
		assertThat(najmlajsi.starostnaSkupina()).isEqualTo("16-24 let");
		assertThat(najmlajsi.aktivniVsajEnkratTedensko()).isEqualTo(90.0); // 11+22+26+31
		assertThat(najmlajsi.nikoli()).isEqualTo(6.0);
		assertThat(najstarejsi.aktivniVsajEnkratTedensko()).isEqualTo(76.0); // 9+37+14+16
		assertThat(najstarejsi.nikoli()).isEqualTo(19.0);
	}

	@Test
	void neveljavenFilter_vrzeNapakoZDovoljenimiVrednostmi() {
		assertThatThrownBy(() -> storitev.porazdelitev("1999", null, null))
				.isInstanceOf(NeveljavenFilterException.class)
				.hasMessageContaining("'leto'")
				.hasMessageContaining("2022 (2022)");
	}
}
