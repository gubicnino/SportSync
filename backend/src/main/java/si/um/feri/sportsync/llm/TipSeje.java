package si.um.feri.sportsync.llm;

import java.util.Arrays;
import java.util.Optional;

/** Vrste sej F1 vikenda; {@code kljucJolpica} je ime polja v odgovoru Jolpica-F1 (dirka nima svojega). */
public enum TipSeje {

	TRENING_1("FirstPractice", "1. prosti trening"),
	TRENING_2("SecondPractice", "2. prosti trening"),
	TRENING_3("ThirdPractice", "3. prosti trening"),
	SPRINT_KVALIFIKACIJE("SprintQualifying", "Sprint kvalifikacije"),
	SPRINT("Sprint", "Sprint"),
	KVALIFIKACIJE("Qualifying", "Kvalifikacije"),
	DIRKA(null, "Dirka");

	private final String kljucJolpica;
	private final String oznaka;

	TipSeje(String kljucJolpica, String oznaka) {
		this.kljucJolpica = kljucJolpica;
		this.oznaka = oznaka;
	}

	public String kljucJolpica() {
		return kljucJolpica;
	}

	public String oznaka() {
		return oznaka;
	}

	/** Ime enum konstante, neobcutljivo na velike crke ({@code dirka} -> {@link #DIRKA}). */
	public static Optional<TipSeje> izImena(String ime) {
		return Arrays.stream(values()).filter(t -> t.name().equalsIgnoreCase(ime)).findFirst();
	}
}
