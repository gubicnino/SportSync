package si.um.feri.sportsync.llm;

import java.time.Instant;

/**
 * En dogodek v odgovoru REST: dejstva z Jolpica-F1 ({@code id} do {@code rezultat}) in komentar
 * LLM ({@code pomembnost}, {@code komentar}, {@code nasvet}; null, ce ga model ni vrnil).
 */
public record DogodekSporeda(
		String id,
		int sezona,
		int round,
		String dirka,
		String proga,
		String drzava,
		TipSeje tip,
		String seja,
		Instant zacetek,
		String zacetekLokalno,
		String status,
		String rezultat,
		Integer pomembnost,
		String komentar,
		String nasvet) {

	public static final String KONCANO = "KONCANO";
	public static final String PRIHAJA = "PRIHAJA";

	public boolean jeKoncan() {
		return KONCANO.equals(status);
	}

	public DogodekSporeda zKomentarjem(LlmKomentarDogodka k) {
		return new DogodekSporeda(id, sezona, round, dirka, proga, drzava, tip, seja, zacetek, zacetekLokalno,
				status, rezultat, k.pomembnost(), k.komentar(), k.nasvet());
	}
}
