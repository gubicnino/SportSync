package si.um.feri.sportsync.pipe;

/** Napake pri komunikaciji prek poimenovane cevi; kontroler jih preslika v HTTP status. */
public abstract sealed class CevException extends RuntimeException {

	CevException(String sporocilo, Throwable vzrok) {
		super(sporocilo, vzrok);
	}

	/** Streznik ne poslusa (ni zagnan) ali so vse instance cevi zasedene – tudi po ponovnih poskusih. */
	public static final class Nedosegljiva extends CevException {
		public Nedosegljiva(String sporocilo, Throwable vzrok) {
			super(sporocilo, vzrok);
		}
	}

	/** Povezava je vzpostavljena, a odgovora ni bilo v dovoljenem casu. */
	public static final class CasovnaOmejitev extends CevException {
		public CasovnaOmejitev(String sporocilo) {
			super(sporocilo, null);
		}
	}

	/** Streznik je odgovoril s sporocilom NAPAKA ali je krsil protokol. */
	public static final class NapakaStreznika extends CevException {
		private final String koda;

		public NapakaStreznika(String koda, String sporocilo) {
			super(sporocilo, null);
			this.koda = koda;
		}

		public String koda() {
			return koda;
		}
	}
}
