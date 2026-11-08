package si.um.feri.sportsync.llm;

import java.time.LocalDate;
import java.util.List;

/**
 * Odgovor {@code POST /api/llm/f1/spored}. {@code model} in {@code prompt} sta null, ce v oknu ni
 * bilo dogodkov (LLM se takrat ne klice); prompt je vrnjen zaradi preglednosti.
 */
public record F1SporedOdgovor(
		String ekipa,
		List<String> dirkaci,
		LocalDate odDatuma,
		LocalDate doDatuma,
		String casovniPas,
		String povzetek,
		List<DogodekSporeda> dogodki,
		String model,
		String prompt) {
}
