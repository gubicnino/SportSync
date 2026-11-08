package si.um.feri.sportsync.llm;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Klic OpenRouter Chat Completions ({@code POST /chat/completions}). Odgovor se zahteva v obliki
 * {@code response_format: json_schema} s shemo {@link LlmSporedOdgovor#SHEMA}. Ce je podanih vec
 * modelov, OpenRouter ob napaki prvega samodejno poskusi naslednjega ({@code models}).
 */
public class OpenRouterClient implements LlmOdjemalec {

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final double TEMPERATURA = 0.4;

	private final String apiKljuc;
	private final String osnovniUrl;
	private final List<String> modeli;
	private final Duration casovnaOmejitev;
	private final HttpClient http;

	public OpenRouterClient(String apiKljuc, String osnovniUrl, List<String> modeli, Duration casovnaOmejitev) {
		if (modeli.isEmpty()) {
			throw new IllegalArgumentException("Navedite vsaj en model (llm.models).");
		}
		this.apiKljuc = apiKljuc;
		this.osnovniUrl = osnovniUrl.endsWith("/") ? osnovniUrl.substring(0, osnovniUrl.length() - 1) : osnovniUrl;
		this.modeli = List.copyOf(modeli);
		this.casovnaOmejitev = casovnaOmejitev;
		this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	}

	public boolean jeNastavljen() {
		return apiKljuc != null && !apiKljuc.isBlank();
	}

	@Override
	public LlmRezultat poslji(String sistemskiPrompt, String uporabniskiPrompt) {
		if (!jeNastavljen()) {
			throw new LlmNiNastavljenException();
		}
		HttpRequest zahtevek = HttpRequest.newBuilder(URI.create(osnovniUrl + "/chat/completions"))
				.timeout(casovnaOmejitev)
				.header("Authorization", "Bearer " + apiKljuc)
				.header("Content-Type", "application/json")
				.header("X-Title", "SportSync")
				.POST(HttpRequest.BodyPublishers.ofString(teloZahtevka(modeli, sistemskiPrompt, uporabniskiPrompt)))
				.build();
		try {
			HttpResponse<String> odgovor = http.send(zahtevek, HttpResponse.BodyHandlers.ofString());
			return razcleniOdgovor(odgovor.statusCode(), odgovor.body());
		} catch (IOException e) {
			throw new ZunanjaStoritevException("OpenRouter ni dosegljiv ali ni odgovoril pravocasno: " + e.getMessage(), e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new ZunanjaStoritevException("Zahtevek na OpenRouter je bil prekinjen.", e);
		}
	}

	static String teloZahtevka(List<String> modeli, String sistemskiPrompt, String uporabniskiPrompt) {
		Map<String, Object> telo = new LinkedHashMap<>();
		if (modeli.size() == 1) {
			telo.put("model", modeli.get(0));
		} else {
			telo.put("models", modeli);
		}
		telo.put("messages", List.of(
				Map.of("role", "system", "content", sistemskiPrompt),
				Map.of("role", "user", "content", uporabniskiPrompt)));
		telo.put("response_format", Map.of(
				"type", "json_schema",
				"json_schema", Map.of("name", "f1_spored", "strict", true, "schema", JSON.readTree(LlmSporedOdgovor.SHEMA))));
		telo.put("temperature", TEMPERATURA);
		return JSON.writeValueAsString(telo);
	}

	/** OpenRouter lahko napako vrne z napacnim HTTP statusom ali s statusom 200 in poljem {@code error}. */
	static LlmRezultat razcleniOdgovor(int status, String telo) {
		JsonNode koren;
		try {
			koren = JSON.readTree(telo);
		} catch (JacksonException e) {
			throw new ZunanjaStoritevException("OpenRouter je vrnil neveljaven odgovor (HTTP " + status + ").", e);
		}
		JsonNode napaka = koren.path("error");
		if (status != 200 || !napaka.isMissingNode()) {
			String sporocilo = napaka.path("message").asString("HTTP " + status);
			String namig = status == 429 ? " Brezplacni modeli imajo omejeno stevilo zahtevkov, poskusite cez minuto." : "";
			throw new ZunanjaStoritevException("OpenRouter: " + sporocilo + "." + namig);
		}
		String vsebina = koren.path("choices").path(0).path("message").path("content").asString("");
		if (vsebina.isBlank()) {
			throw new ZunanjaStoritevException("OpenRouter je vrnil prazen odgovor modela.");
		}
		return new LlmRezultat(vsebina, koren.path("model").asString(""));
	}
}
