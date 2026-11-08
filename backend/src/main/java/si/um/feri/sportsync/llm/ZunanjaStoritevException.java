package si.um.feri.sportsync.llm;

/** Jolpica-F1 ali OpenRouter nista dosegljiva ali sta vrnila neuporaben odgovor (REST vrne 502). */
public class ZunanjaStoritevException extends RuntimeException {

	public ZunanjaStoritevException(String sporocilo) {
		super(sporocilo);
	}

	public ZunanjaStoritevException(String sporocilo, Throwable vzrok) {
		super(sporocilo, vzrok);
	}
}
