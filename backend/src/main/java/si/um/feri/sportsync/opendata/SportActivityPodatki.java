package si.um.feri.sportsync.opendata;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import si.um.feri.sportsync.opendata.SportActivityEntry.Kategorija;

/**
 * Podatki tabele 0887601S, preslikani iz {@link PxFile} v seznam {@link SportActivityEntry}.
 *
 * @param nalozeno od kod so bili podatki nalozeni (zivo s SURS ali lokalna kopija)
 * @param posodobljeno datum zadnje posodobitve vira ({@code LAST-UPDATED}), lahko {@code null}
 */
public record SportActivityPodatki(
		String naslov,
		String enota,
		String nalozeno,
		LocalDate posodobljeno,
		List<Kategorija> leta,
		List<Kategorija> spoli,
		List<Kategorija> starostneSkupine,
		List<Kategorija> pogostosti,
		List<SportActivityEntry> zapisi) {

	static final String LETO = "LETO";
	static final String SPOL = "SPOL";
	static final String STAROST = "STAROSTNA SKUPINA";
	private static final DateTimeFormatter PX_DATUM = DateTimeFormatter.ofPattern("yyyyMMdd");

	public static SportActivityPodatki izPx(PxFile px, String nalozeno) {
		if (!px.stub().equals(List.of(LETO, SPOL, STAROST)) || px.heading().size() != 1) {
			throw new IllegalArgumentException("Nepricakovana struktura tabele: " + px.dimenzije());
		}
		List<Kategorija> leta = kategorije(px, LETO);
		List<Kategorija> spoli = kategorije(px, SPOL);
		List<Kategorija> starosti = kategorije(px, STAROST);
		List<Kategorija> pogostosti = kategorije(px, px.heading().get(0));

		List<SportActivityEntry> zapisi = new ArrayList<>();
		for (int l = 0; l < leta.size(); l++) {
			for (int s = 0; s < spoli.size(); s++) {
				for (int a = 0; a < starosti.size(); a++) {
					for (int p = 0; p < pogostosti.size(); p++) {
						zapisi.add(new SportActivityEntry(leta.get(l), spoli.get(s), starosti.get(a),
								pogostosti.get(p), px.vrednost(l, s, a, p)));
					}
				}
			}
		}
		return new SportActivityPodatki(
				px.metapodatki().getOrDefault("DESCRIPTION", px.metapodatki().get("TITLE")),
				px.metapodatki().getOrDefault("UNITS", "%"),
				nalozeno,
				datum(px.metapodatki().get("LAST-UPDATED")),
				leta, spoli, starosti, pogostosti, List.copyOf(zapisi));
	}

	private static List<Kategorija> kategorije(PxFile px, String dimenzija) {
		List<String> oznake = px.vrednosti().get(dimenzija);
		List<String> kode = px.kode().getOrDefault(dimenzija, oznake);
		List<Kategorija> kategorije = new ArrayList<>();
		for (int i = 0; i < oznake.size(); i++) {
			kategorije.add(new Kategorija(kode.get(i), krajsaOznaka(oznake.get(i))));
		}
		return List.copyOf(kategorije);
	}

	/** SURS zapise skupno kategorijo kot {@code "Spol - SKUPAJ"}; za prikaz zadostuje {@code "SKUPAJ"}. */
	private static String krajsaOznaka(String oznaka) {
		return oznaka.endsWith(" - SKUPAJ") ? "SKUPAJ" : oznaka;
	}

	/** {@code LAST-UPDATED} je oblike {@code "20260416 10:30"}. */
	private static LocalDate datum(String vrednost) {
		if (vrednost == null || vrednost.length() < 8) {
			return null;
		}
		try {
			return LocalDate.parse(vrednost.substring(0, 8), PX_DATUM);
		} catch (DateTimeParseException e) {
			return null;
		}
	}
}
