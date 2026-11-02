package si.um.feri.sportsync.opendata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/** Bere priloženo kopijo {@code data/0887601S.PX} (brez omrežja). */
class PxParserTest {

	private static final Charset CP1250 = Charset.forName("windows-1250");

	private static PxFile tabela() throws IOException {
		return PxParser.parse(Files.readAllBytes(Path.of("data/0887601S.PX")));
	}

	@Test
	void parse_prebereDimenzijeInKategorije() throws IOException {
		PxFile px = tabela();

		assertThat(px.stub()).containsExactly("LETO", "SPOL", "STAROSTNA SKUPINA");
		assertThat(px.heading()).containsExactly("POGOSTOST UKVARJANJA S ŠPORTNO ALI REKREATIVNO TELESNO AKTIVNOSTJO");
		assertThat(px.vrednosti().get("LETO")).containsExactly("2022", "2025");
		assertThat(px.vrednosti().get("SPOL")).containsExactly("Spol - SKUPAJ", "Moški", "Ženske");
		assertThat(px.vrednosti().get("STAROSTNA SKUPINA")).hasSize(7).contains("65 let ali več");
		assertThat(px.vrednosti().get(px.heading().get(0)))
				.containsExactly("Dvakrat ali večkrat na dan", "Enkrat na dan", "4 do 6-krat na teden",
						"1 do 3-krat na teden", "Manj kot enkrat na teden", "Nikoli");
		assertThat(px.kode().get("SPOL")).containsExactly("TOT", "1", "2");
		assertThat(px.podatki()).hasSize(2 * 3 * 7 * 6);
		assertThat(px.metapodatki()).containsEntry("UNITS", "%").containsEntry("CODEPAGE", "windows-1250");
	}

	@Test
	void parse_preslikaVrsticeNaKombinacijeDimenzij() throws IOException {
		PxFile px = tabela();

		// 2025, SKUPAJ, SKUPAJ: "8 27 19 27 6 13"
		assertThat(px.vrednost(1, 0, 0, 5)).isEqualTo(13.0); // Nikoli
		assertThat(px.vrednost(1, 0, 0, 0)).isEqualTo(8.0);
		// prva in zadnja celica tabele
		assertThat(px.vrednost(0, 0, 0, 0)).isEqualTo(8.0);
		assertThat(px.vrednost(1, 2, 6, 5)).isEqualTo(19.0);
		// 2025, Moški, SKUPAJ: "8 25 19 27 7 14"
		assertThat(px.vrednost(1, 1, 0, 5)).isEqualTo(14.0);
	}

	@Test
	void parse_manjkajoceVrednostiVecvrsticniNiziInPrevodi() {
		String px = """
				CHARSET="ANSI";
				CODEPAGE="windows-1250";
				TITLE="Dolg naslov, ki je "
				"razdeljen v dve vrstici; s podpicjem";
				TITLE[en]="English title";
				STUB="SPOL";
				HEADING="LETO";
				VALUES("SPOL")="Moški",
				"Ženske";
				VALUES[en]("SPOL")="Men","Women";
				VALUES("LETO")="2022","2025";
				CODES("SPOL")="1","2";
				DATA=
				1.5 ".."
				"-" 4;
				""";

		PxFile rezultat = PxParser.parse(px.getBytes(CP1250));

		assertThat(rezultat.metapodatki().get("TITLE")).isEqualTo("Dolg naslov, ki je razdeljen v dve vrstici; s podpicjem");
		assertThat(rezultat.vrednosti().get("SPOL")).containsExactly("Moški", "Ženske");
		assertThat(rezultat.vrednost(0, 0)).isEqualTo(1.5);
		assertThat(rezultat.vrednost(0, 1)).isNull();
		assertThat(rezultat.vrednost(1, 0)).isNull();
		assertThat(rezultat.vrednost(1, 1)).isEqualTo(4.0);
	}

	@Test
	void parse_napacnoSteviloVrednostiVrzeNapako() {
		String px = """
				STUB="A";
				HEADING="B";
				VALUES("A")="a1","a2";
				VALUES("B")="b1";
				DATA=
				1;
				""";

		assertThatThrownBy(() -> PxParser.parse(px.getBytes(CP1250)))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("pricakovanih 2");
	}

	@Test
	void parse_brezDataVrzeNapako() {
		assertThatThrownBy(() -> PxParser.parse("<html>Not found</html>".getBytes(CP1250)))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("DATA=");
	}
}
