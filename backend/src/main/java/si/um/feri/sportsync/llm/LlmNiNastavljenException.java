package si.um.feri.sportsync.llm;

/** Manjka API kljuc za OpenRouter (REST vrne 503). */
public class LlmNiNastavljenException extends RuntimeException {

	public LlmNiNastavljenException() {
		super("Storitev LLM ni nastavljena: nastavite okoljsko spremenljivko OPENROUTER_API_KEY in ponovno zazenite aplikacijo.");
	}
}
