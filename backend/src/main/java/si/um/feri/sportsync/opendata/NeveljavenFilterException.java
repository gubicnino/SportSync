package si.um.feri.sportsync.opendata;

/** Parameter filtra ima vrednost, ki je v tabeli ni (REST vrne 400). */
public class NeveljavenFilterException extends RuntimeException {

	public NeveljavenFilterException(String sporocilo) {
		super(sporocilo);
	}
}
