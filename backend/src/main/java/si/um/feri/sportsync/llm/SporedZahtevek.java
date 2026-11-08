package si.um.feri.sportsync.llm;

import java.time.LocalDate;
import java.util.List;

/**
 * Telo {@code POST /api/llm/f1/spored}. {@code okno} je stevilo dni pred in po datumu (3, 7 ali 14),
 * {@code casovniPas} IANA ime iz brskalnika, {@code seje} imena {@link TipSeje} (prazno = vse).
 */
public record SporedZahtevek(
		String ekipaId,
		LocalDate datum,
		Integer okno,
		String casovniPas,
		List<String> seje,
		String opomba) {
}
