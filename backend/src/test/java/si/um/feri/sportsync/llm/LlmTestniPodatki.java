package si.um.feri.sportsync.llm;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import si.um.feri.sportsync.llm.F1Podatki.Ekipa;
import si.um.feri.sportsync.llm.F1Podatki.RezultatDirke;
import si.um.feri.sportsync.llm.F1Podatki.Seja;
import si.um.feri.sportsync.llm.F1Podatki.Uvrstitev;

/**
 * Lazni odjemalci za teste. "Danes" je 10. 11. 2026: VN Brazilije (8. 11.) je koncana, VN Las
 * Vegasa (21./22. 11.) prihaja.
 */
final class LlmTestniPodatki {

	static final Clock URA = Clock.fixed(Instant.parse("2026-11-10T12:00:00Z"), ZoneOffset.UTC);

	static final String VELJAVEN_ODGOVOR = """
			{"povzetek": "Ferrari po Braziliji lovi drugo mesto.",
			 "dogodki": [
			   {"id": "E1", "pomembnost": 4, "komentar": "Leclerc je bil tretji.", "nasvet": "Poglejte posnetek."},
			   {"id": "E3", "pomembnost": 5, "komentar": "Nocna dirka v Las Vegasu.", "nasvet": "Nastavite budilko."},
			   {"id": "E99", "pomembnost": 1, "komentar": "neobstojec", "nasvet": "-"}
			 ]}
			""";

	private LlmTestniPodatki() {
	}

	/** Sezona 2026: kvalifikacije in dirka v Braziliji (round 21) in Las Vegasu (round 22). */
	static class LazniPodatki implements F1Podatki {

		int klicevRezultatov;
		boolean napaka;

		@Override
		public List<Ekipa> ekipe(int sezona) {
			preveriNapako();
			return List.of(new Ekipa("ferrari", "Ferrari"), new Ekipa("mclaren", "McLaren"));
		}

		@Override
		public List<Seja> koledar(int sezona) {
			preveriNapako();
			if (sezona != 2026) {
				return List.of();
			}
			return List.of(
					seja(21, "Brazilian Grand Prix", "Interlagos", "Brazil", TipSeje.KVALIFIKACIJE, "2026-11-07T18:00:00Z"),
					seja(21, "Brazilian Grand Prix", "Interlagos", "Brazil", TipSeje.DIRKA, "2026-11-08T17:00:00Z"),
					seja(22, "Las Vegas Grand Prix", "Las Vegas Strip", "USA", TipSeje.KVALIFIKACIJE, "2026-11-21T04:00:00Z"),
					seja(22, "Las Vegas Grand Prix", "Las Vegas Strip", "USA", TipSeje.DIRKA, "2026-11-22T04:00:00Z"));
		}

		@Override
		public List<RezultatDirke> rezultati(int sezona, String ekipaId) {
			preveriNapako();
			klicevRezultatov++;
			return List.of(
					new RezultatDirke(2026, 20, List.of(new Uvrstitev("Leclerc", "5", "10", "Finished"))),
					new RezultatDirke(2026, 21, List.of(
							new Uvrstitev("Leclerc", "3", "15", "Finished"),
							new Uvrstitev("Hamilton", "R", "0", "Collision"))));
		}

		@Override
		public List<String> dirkaci(int sezona, String ekipaId) {
			return List.of("Rezervni");
		}

		private void preveriNapako() {
			if (napaka) {
				throw new ZunanjaStoritevException("Jolpica-F1 ni dosegljiva: test");
			}
		}

		private static Seja seja(int round, String dirka, String proga, String drzava, TipSeje tip, String zacetek) {
			return new Seja(2026, round, dirka, proga, drzava, tip, Instant.parse(zacetek), true);
		}
	}

	/** Vraca vnaprej pripravljene odgovore po vrsti in si zapomni poslane prompte. */
	static class LazenLlm implements LlmOdjemalec {

		final List<String> poslaniPrompti = new ArrayList<>();
		private final Deque<String> odgovori;

		LazenLlm(String... odgovori) {
			this.odgovori = new ArrayDeque<>(List.of(odgovori));
		}

		@Override
		public LlmRezultat poslji(String sistemskiPrompt, String uporabniskiPrompt) {
			poslaniPrompti.add(uporabniskiPrompt);
			return new LlmRezultat(odgovori.isEmpty() ? "" : odgovori.pop(), "testni/model:free");
		}
	}
}
