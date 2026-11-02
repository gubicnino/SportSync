package si.um.feri.sportsync.opendata;

/**
 * Ena celica tabele SURS 0887601S: delez oseb (%) z dano pogostostjo sportne aktivnosti v
 * kombinaciji leta, spola in starostne skupine. {@code delez} je {@code null}, ce ga vir ne navaja.
 */
public record SportActivityEntry(
		Kategorija leto,
		Kategorija spol,
		Kategorija starostnaSkupina,
		Kategorija pogostost,
		Double delez) {

	/** Kategorija dimenzije: koda iz {@code CODES} (za filtre v URL-ju) in oznaka iz {@code VALUES}. */
	public record Kategorija(String koda, String oznaka) {
	}
}
