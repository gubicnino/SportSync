package si.um.feri.sportsync.llm;

import java.util.List;
import java.util.Objects;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Besedilo odgovora LLM pretvori v {@link LlmSporedOdgovor}. Nekateri brezplacni modeli kljub
 * {@code response_format} JSON zavijejo v {@code ```json ... ```} ali dodajo uvodni stavek, zato se
 * vzame del od prvega <code>{</code> do zadnjega <code>}</code>.
 */
final class LlmOdgovorParser {

	private static final JsonMapper JSON = JsonMapper.builder()
			.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.build();
	private static final int MIN_POMEMBNOST = 1;
	private static final int MAX_POMEMBNOST = 5;

	private LlmOdgovorParser() {
	}

	static LlmSporedOdgovor razcleni(String vsebina) {
		int zacetek = vsebina.indexOf('{');
		int konec = vsebina.lastIndexOf('}');
		if (zacetek < 0 || konec <= zacetek) {
			throw new NeveljavenOdgovorLlmException("Odgovor modela ne vsebuje JSON objekta.");
		}
		LlmSporedOdgovor odgovor;
		try {
			odgovor = JSON.readValue(vsebina.substring(zacetek, konec + 1), LlmSporedOdgovor.class);
		} catch (JacksonException e) {
			throw new NeveljavenOdgovorLlmException("Odgovor modela ni veljaven JSON po shemi: " + e.getOriginalMessage());
		}
		if (odgovor.povzetek() == null || odgovor.povzetek().isBlank() || odgovor.dogodki() == null) {
			throw new NeveljavenOdgovorLlmException("V odgovoru modela manjkata polji 'povzetek' ali 'dogodki'.");
		}
		return new LlmSporedOdgovor(odgovor.povzetek().strip(), uredi(odgovor.dogodki()));
	}

	/** Odstrani komentarje brez id-ja in pomembnost omeji na 1-5 (manjkajoca ostane null). */
	private static List<LlmKomentarDogodka> uredi(List<LlmKomentarDogodka> komentarji) {
		return komentarji.stream()
				.filter(Objects::nonNull)
				.filter(k -> k.id() != null && !k.id().isBlank())
				.map(k -> new LlmKomentarDogodka(k.id().strip(), omeji(k.pomembnost()), k.komentar(), k.nasvet()))
				.toList();
	}

	private static Integer omeji(Integer pomembnost) {
		return pomembnost == null ? null : Math.max(MIN_POMEMBNOST, Math.min(MAX_POMEMBNOST, pomembnost));
	}

	/** Model je odgovoril, a ne v pricakovani obliki; storitev v tem primeru zahtevek enkrat ponovi. */
	static class NeveljavenOdgovorLlmException extends ZunanjaStoritevException {

		NeveljavenOdgovorLlmException(String sporocilo) {
			super(sporocilo);
		}
	}
}
