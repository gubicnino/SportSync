package si.um.feri.sportsync.llm;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Sestavi prompt za LLM. Sistemski prompt so stalna pravila in JSON shema, uporabniski prompt pa
 * se vsakic sestavi iz vnosa uporabnika (ekipa, datum, okno, casovni pas, zelja) in dejanskih
 * podatkov z Jolpica-F1 (seje v oknu, rezultati, dirkaci).
 */
final class PromptBuilder {

	private static final Locale SL = Locale.forLanguageTag("sl");
	private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("d. M. yyyy", SL);
	private static final DateTimeFormatter DAN_DATUM = DateTimeFormatter.ofPattern("EEE d. M. yyyy", SL);
	private static final DateTimeFormatter DAN_DATUM_URA = DateTimeFormatter.ofPattern("EEE d. M. yyyy 'ob' HH:mm", SL);

	private PromptBuilder() {
	}

	/** Vse, kar uporabniski prompt potrebuje; {@code dogodki} so ze filtrirani na okno in izbrane seje. */
	record Kontekst(
			String ekipa,
			List<String> dirkaci,
			LocalDate datum,
			LocalDate odDatuma,
			LocalDate doDatuma,
			LocalDate danes,
			ZoneId casovniPas,
			String opomba,
			List<DogodekSporeda> dogodki) {
	}

	static String sistemski() {
		return """
				Si strokovnjak za Formulo 1 in pomočnik aplikacije SportSync. Odgovarjaš v slovenščini.
				Pravila:
				- Datumi, ure in rezultati v sporočilu uporabnika so preverjeni podatki. Uporabi samo njih; \
				ne izmišljuj si rezultatov, uvrstitev, datumov ali ur.
				- Za končane dogodke napiši kratek povzetek z vidika uporabnikove ekipe, za prihajajoče kratek predogled.
				- Če pri končani dirki rezultat ni podan, rezultata ne ugibaj.
				- "pomembnost" je celo število od 1 (lahko izpustiš) do 5 (ne smeš zamuditi).
				- Ure pri dogodkih so že v uporabnikovem lokalnem času. Ne pretvarjaj jih in jih ne preračunavaj; \
				če uro omeniš, jo prepiši točno tako, kot je podana.
				- "nasvet" je en stavek: kdaj si dogodek ogledati ali na kaj biti pozoren.
				- Za vsak dogodek uporabi točno tak "id", kot je v oglatih oklepajih (npr. E1).
				- Vrni izključno en JSON objekt, brez dodatnega besedila in brez oznak ```, po tej JSON shemi:
				""" + LlmSporedOdgovor.SHEMA;
	}

	static String uporabniski(Kontekst k) {
		StringBuilder p = new StringBuilder();
		p.append("Navijam za ekipo ").append(k.ekipa());
		if (!k.dirkaci().isEmpty()) {
			p.append(" (dirkači: ").append(String.join(", ", k.dirkaci())).append(')');
		}
		p.append(".\n");
		p.append("Moj časovni pas je ").append(k.casovniPas().getId())
				.append(", danes je ").append(DAN_DATUM.format(k.danes())).append(".\n");
		p.append("Zanima me obdobje od ").append(DATUM.format(k.odDatuma()))
				.append(" do ").append(DATUM.format(k.doDatuma()))
				.append(" (okoli ").append(DATUM.format(k.datum())).append(").\n");
		if (!k.opomba().isEmpty()) {
			p.append("Moja želja glede vsebine: \"").append(k.opomba()).append("\"\n");
		}
		p.append("\nDogodki v tem obdobju (preverjeni podatki, ure so v mojem lokalnem času):\n");
		k.dogodki().forEach(d -> p.append(vrstica(d)).append('\n'));
		p.append("\nZa vsak dogodek vrni komentar, pomembnost in nasvet, ")
				.append("na koncu pa kratek skupni povzetek obdobja za navijača ekipe ").append(k.ekipa()).append('.');
		return p.toString();
	}

	/** npr. {@code sob. 21. 11. 2026 ob 05:00}; ce ura ni znana, samo datum (UTC). */
	static String lokalniCas(Instant zacetek, ZoneId casovniPas, boolean casZnan) {
		if (!casZnan) {
			return DAN_DATUM.format(zacetek.atZone(ZoneOffset.UTC)) + " (ura ni znana)";
		}
		return DAN_DATUM_URA.format(zacetek.atZone(casovniPas));
	}

	private static String vrstica(DogodekSporeda d) {
		StringBuilder v = new StringBuilder("- [").append(d.id()).append("] ")
				.append(d.dirka()).append(", ").append(d.proga()).append(" (").append(d.drzava()).append(")")
				.append(" | ").append(d.seja())
				.append(" | ").append(d.zacetekLokalno())
				.append(" | ").append(d.jeKoncan() ? "končano" : "prihaja");
		if (d.tip() == TipSeje.DIRKA && d.jeKoncan()) {
			v.append(" | rezultat ekipe: ").append(d.rezultat() != null ? d.rezultat() : "še ni na voljo");
		}
		return v.toString();
	}
}
