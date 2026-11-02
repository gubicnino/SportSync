package si.um.feri.sportsync.opendata;

import java.util.List;

import si.um.feri.sportsync.opendata.SportActivityEntry.Kategorija;

/** JSON odgovori koncne tocke {@code /api/opendata/sport-activity}. */
public final class SportActivityOdgovori {

	private SportActivityOdgovori() {
	}

	/** Porazdelitev po pogostosti za eno leto, spol in starostno skupino. */
	public record Porazdelitev(
			Izbrano izbrano,
			List<DelezPogostosti> podatki,
			Double aktivniVsajEnkratTedensko,
			Filtri filtri,
			Vir vir) {
	}

	/** {@code primerjava=leti}: razlika v odstotnih tockah med prvim in zadnjim letom. */
	public record Primerjava(
			Izbrano izbrano,
			String letoOd,
			String letoDo,
			List<PrimerjavaPogostosti> podatki,
			Double aktivniOd,
			Double aktivniDo,
			Filtri filtri,
			Vir vir) {
	}

	/** Delez aktivnih (vsaj 1x tedensko) in neaktivnih po starostnih skupinah. */
	public record PoStarosti(Izbrano izbrano, List<AktivnostStarosti> podatki, Filtri filtri, Vir vir) {
	}

	public record DelezPogostosti(String pogostost, Double delez) {
	}

	public record PrimerjavaPogostosti(String pogostost, Double delezOd, Double delezDo, Double razlika) {
	}

	public record AktivnostStarosti(String starostnaSkupina, Double aktivniVsajEnkratTedensko, Double nikoli) {
	}

	/** Izbrane kategorije; {@code null} pomeni, da se po tej dimenziji ne filtrira. */
	public record Izbrano(Kategorija leto, Kategorija spol, Kategorija starostnaSkupina) {
	}

	/** Dovoljene vrednosti filtrov (za {@code <select>} na strani). */
	public record Filtri(List<Kategorija> leto, List<Kategorija> spol, List<Kategorija> starost) {
	}

	public record Vir(
			String naslov,
			String izvor,
			String url,
			String licenca,
			String nalozeno,
			String posodobljeno) {
	}
}
