package si.um.feri.sportsync.llm;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Vir dejanskih podatkov F1 (koledar, ekipe, rezultati). Implementacija: {@link JolpicaClient}. */
public interface F1Podatki {

	List<Ekipa> ekipe(int sezona);

	List<Seja> koledar(int sezona);

	/** Rezultati dirk izbrane ekipe v sezoni, ena vrstica na dirko. */
	List<RezultatDirke> rezultati(int sezona, String ekipaId);

	/** Dirkaci, ki so prijavljeni za ekipo (uporabi se, ce ekipa v sezoni se nima rezultatov). */
	List<String> dirkaci(int sezona, String ekipaId);

	/** Zmagovalci dirk sezone (krog → ime in priimek). */
	default Map<Integer, String> zmagovalci(int sezona) {
		return Map.of();
	}

	record Ekipa(String id, String ime) {
	}

	/** Ena seja vikenda; {@code casZnan=false} pomeni, da Jolpica pozna samo datum (starejse sezone). */
	record Seja(int sezona, int round, String dirka, String proga, String drzava,
			TipSeje tip, Instant zacetek, boolean casZnan) {
	}

	record RezultatDirke(int sezona, int round, List<Uvrstitev> uvrstitve) {

		/** npr. {@code Leclerc P3 (15 t.), Hamilton P4 (12 t.)} */
		public String opis() {
			return String.join(", ", uvrstitve.stream().map(Uvrstitev::opis).toList());
		}
	}

	record Uvrstitev(String dirkac, String mesto, String tocke, String status) {

		public String opis() {
			boolean uvrscen = !mesto.isEmpty() && mesto.chars().allMatch(Character::isDigit);
			String polozaj = uvrscen ? "P" + mesto : "odstop (" + status + ")";
			return dirkac + " " + polozaj + " (" + tocke + " t.)";
		}
	}
}
