package si.um.feri.sportsync.llm;

import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Naloga 4 (LLM): spored F1 z Jolpica-F1 + komentar modela prek OpenRouterja. Vklopi se s profilom
 * {@code llm} (glej {@code application-llm.properties}); API kljuc je v {@code OPENROUTER_API_KEY}.
 */
@Configuration
@ConditionalOnProperty(name = "llm.enabled", havingValue = "true")
public class LlmConfig {

	private static final Logger log = LoggerFactory.getLogger(LlmConfig.class);

	@Bean
	F1Podatki f1Podatki(
			@Value("${llm.jolpica-url:https://api.jolpi.ca/ergast/f1}") String url,
			@Value("${llm.jolpica-timeout-ms:10000}") long casovnaOmejitevMs) {
		return new JolpicaClient(url, Duration.ofMillis(casovnaOmejitevMs));
	}

	@Bean
	LlmOdjemalec llmOdjemalec(
			@Value("${llm.api-key:}") String apiKljuc,
			@Value("${llm.base-url:https://openrouter.ai/api/v1}") String url,
			@Value("${llm.models}") String modeli,
			@Value("${llm.timeout-ms:90000}") long casovnaOmejitevMs) {
		List<String> seznam = brezplacni(modeli);
		OpenRouterClient odjemalec = new OpenRouterClient(ocistiKljuc(apiKljuc), url, seznam,
				Duration.ofMillis(casovnaOmejitevMs));
		if (odjemalec.jeNastavljen()) {
			log.info("OpenRouter nastavljen, modeli: {}", seznam);
		} else {
			log.warn("OPENROUTER_API_KEY ni nastavljen: seznam ekip deluje, spored bo vrnil 503.");
		}
		return odjemalec;
	}

	/** Dovoljeni so samo modeli s pripono {@code :free}, da zahtevek nikoli ne more biti placljiv. */
	static List<String> brezplacni(String modeli) {
		List<String> seznam = Arrays.stream(modeli.split(",")).map(String::strip).filter(m -> !m.isEmpty()).toList();
		for (String m : seznam) {
			if (!m.endsWith(":free")) {
				throw new IllegalArgumentException("Model '" + m + "' ni brezplacen (llm.models dovoli samo ':free').");
			}
		}
		return seznam;
	}

	/** V .env se pogosto napise {@code KLJUC="vrednost"}; .properties bi narekovaje vzel dobesedno. */
	static String ocistiKljuc(String kljuc) {
		String k = kljuc == null ? "" : kljuc.strip();
		boolean vNarekovajih = k.length() >= 2
				&& (k.startsWith("\"") && k.endsWith("\"") || k.startsWith("'") && k.endsWith("'"));
		return vNarekovajih ? k.substring(1, k.length() - 1).strip() : k;
	}

	@Bean
	F1SporedService f1SporedService(F1Podatki podatki, LlmOdjemalec llm) {
		return new F1SporedService(podatki, llm, Clock.systemUTC());
	}
}
