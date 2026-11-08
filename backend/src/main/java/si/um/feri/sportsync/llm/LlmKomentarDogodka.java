package si.um.feri.sportsync.llm;

/** Komentar LLM za en dogodek; {@code id} se nanasa na {@link DogodekSporeda#id()}. */
public record LlmKomentarDogodka(String id, Integer pomembnost, String komentar, String nasvet) {
}
