package si.um.feri.sportsync.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import si.um.feri.sportsync.llm.LlmOdjemalec.LlmRezultat;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OpenRouterClientTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	@Test
	void teloZahtevka_vsebujeSporocilaInJsonShemo() {
		JsonNode telo = JSON.readTree(OpenRouterClient.teloZahtevka(List.of("a/model:free"), "sistem", "uporabnik"));

		assertThat(telo.path("model").asString()).isEqualTo("a/model:free");
		assertThat(telo.path("messages").path(0).path("role").asString()).isEqualTo("system");
		assertThat(telo.path("messages").path(1).path("content").asString()).isEqualTo("uporabnik");
		JsonNode format = telo.path("response_format");
		assertThat(format.path("type").asString()).isEqualTo("json_schema");
		assertThat(format.path("json_schema").path("strict").asBoolean()).isTrue();
		assertThat(format.path("json_schema").path("schema").path("required").toString()).contains("povzetek", "dogodki");
	}

	@Test
	void teloZahtevka_vecModelov_seznamZaRezervo() {
		JsonNode telo = JSON.readTree(OpenRouterClient.teloZahtevka(List.of("a:free", "b:free"), "s", "u"));

		assertThat(telo.has("model")).isFalse();
		assertThat(telo.path("models").size()).isEqualTo(2);
	}

	@Test
	void razcleniOdgovor_vrneVsebinoInModel() {
		String telo = """
				{"model": "a/model:free", "choices": [{"message": {"role": "assistant", "content": "{\\"povzetek\\": \\"x\\"}"}}]}
				""";

		LlmRezultat rezultat = OpenRouterClient.razcleniOdgovor(200, telo);

		assertThat(rezultat.vsebina()).isEqualTo("{\"povzetek\": \"x\"}");
		assertThat(rezultat.model()).isEqualTo("a/model:free");
	}

	@Test
	void razcleniOdgovor_napake() {
		assertThatThrownBy(() -> OpenRouterClient.razcleniOdgovor(429, "{\"error\": {\"message\": \"Rate limit exceeded\"}}"))
				.isInstanceOf(ZunanjaStoritevException.class)
				.hasMessageContaining("Rate limit exceeded")
				.hasMessageContaining("cez minuto");
		assertThatThrownBy(() -> OpenRouterClient.razcleniOdgovor(200, "{\"error\": {\"message\": \"Provider error\"}}"))
				.hasMessageContaining("Provider error");
		assertThatThrownBy(() -> OpenRouterClient.razcleniOdgovor(200, "{\"choices\": []}"))
				.hasMessageContaining("prazen");
		assertThatThrownBy(() -> OpenRouterClient.razcleniOdgovor(502, "<html>"))
				.isInstanceOf(ZunanjaStoritevException.class);
	}

	@Test
	void kljucIzEnv_brezNarekovajevInPresledkov() {
		assertThat(LlmConfig.ocistiKljuc(" \"sk-or-abc\" ")).isEqualTo("sk-or-abc");
		assertThat(LlmConfig.ocistiKljuc("'sk-or-abc'")).isEqualTo("sk-or-abc");
		assertThat(LlmConfig.ocistiKljuc("sk-or-abc")).isEqualTo("sk-or-abc");
		assertThat(LlmConfig.ocistiKljuc(null)).isEmpty();
	}

	@Test
	void brezKljuca_niNastavljen() {
		OpenRouterClient odjemalec = new OpenRouterClient("", "https://openrouter.ai/api/v1", List.of("a:free"),
				Duration.ofSeconds(1));

		assertThat(odjemalec.jeNastavljen()).isFalse();
		assertThatThrownBy(() -> odjemalec.poslji("s", "u")).isInstanceOf(LlmNiNastavljenException.class);
	}
}
