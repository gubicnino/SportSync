package si.um.feri.sportsync.llm;

/** Vnos uporabnika ni veljaven (REST vrne 400). */
public class NeveljavenZahtevekException extends RuntimeException {

	public NeveljavenZahtevekException(String sporocilo) {
		super(sporocilo);
	}
}
