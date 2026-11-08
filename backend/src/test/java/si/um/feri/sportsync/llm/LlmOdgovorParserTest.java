package si.um.feri.sportsync.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import si.um.feri.sportsync.llm.LlmOdgovorParser.NeveljavenOdgovorLlmException;

class LlmOdgovorParserTest {

	@Test
	void veljavenJson_seDeserializiraVRecord() {
		LlmSporedOdgovor odgovor = LlmOdgovorParser.razcleni(LlmTestniPodatki.VELJAVEN_ODGOVOR);

		assertThat(odgovor.povzetek()).isEqualTo("Ferrari po Braziliji lovi drugo mesto.");
		assertThat(odgovor.dogodki()).hasSize(3);
		assertThat(odgovor.dogodki().get(0))
				.isEqualTo(new LlmKomentarDogodka("E1", 4, "Leclerc je bil tretji.", "Poglejte posnetek."));
	}

	@Test
	void jsonVBlokuKodeInZDodatnimBesedilom() {
		String vsebina = """
				Tukaj je odgovor:
				```json
				{"povzetek": "Kratko.", "dogodki": [], "dodatnoPolje": true}
				```
				""";

		LlmSporedOdgovor odgovor = LlmOdgovorParser.razcleni(vsebina);

		assertThat(odgovor.povzetek()).isEqualTo("Kratko.");
		assertThat(odgovor.dogodki()).isEmpty();
	}

	@Test
	void pomembnostSeOmejiInKomentarjiBrezIdSeOdstranijo() {
		String vsebina = """
				{"povzetek": "P", "dogodki": [
				  {"id": "E1", "pomembnost": 9, "komentar": "a", "nasvet": "b"},
				  {"id": "E2", "pomembnost": 0, "komentar": "a", "nasvet": "b"},
				  {"pomembnost": 3, "komentar": "brez id", "nasvet": "b"}
				]}
				""";

		LlmSporedOdgovor odgovor = LlmOdgovorParser.razcleni(vsebina);

		assertThat(odgovor.dogodki()).extracting(LlmKomentarDogodka::pomembnost).containsExactly(5, 1);
	}

	@Test
	void neveljavniOdgovori() {
		assertThatThrownBy(() -> LlmOdgovorParser.razcleni("Oprostite, ne vem."))
				.isInstanceOf(NeveljavenOdgovorLlmException.class);
		assertThatThrownBy(() -> LlmOdgovorParser.razcleni("{\"povzetek\": \"x\", \"dogodki\": [ }"))
				.isInstanceOf(NeveljavenOdgovorLlmException.class);
		assertThatThrownBy(() -> LlmOdgovorParser.razcleni("{\"dogodki\": []}"))
				.isInstanceOf(NeveljavenOdgovorLlmException.class)
				.hasMessageContaining("povzetek");
	}
}
