package si.um.feri.sportsync.llm;

/** Poslje prompt jezikovnemu modelu. Implementacija: {@link OpenRouterClient}; v testih lazen odjemalec. */
public interface LlmOdjemalec {

	/** @return besedilo odgovora (pricakovan JSON) in ime modela, ki je dejansko odgovoril */
	LlmRezultat poslji(String sistemskiPrompt, String uporabniskiPrompt);

	record LlmRezultat(String vsebina, String model) {
	}
}
