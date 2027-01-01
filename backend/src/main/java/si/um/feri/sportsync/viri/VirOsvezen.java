package si.um.feri.sportsync.viri;

/** Sporocilo na event busu: prenos iz vira se je koncal ({@code napaka} je null ob uspehu). */
public record VirOsvezen(Vir vir, String opis, String napaka) {

	public boolean uspeh() {
		return napaka == null;
	}
}
