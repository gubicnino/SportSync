package si.um.feri.sportsync.opendata;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Rezultat razclenjevanja PC-Axis datoteke: dimenzije ({@code STUB} + {@code HEADING}), imena
 * kategorij ({@code VALUES}), kode ({@code CODES}) in vrednosti iz {@code DATA}. Upostevan je le
 * privzeti jezik datoteke (kljuci z oznako jezika, npr. {@code TITLE[en]}, so izpusceni).
 *
 * @param metapodatki kljuci brez argumenta, npr. {@code TITLE}, {@code UNITS}, {@code LAST-UPDATED}
 * @param podatki vrednosti v vrstnem redu PX (zadnja dimenzija se spreminja najhitreje);
 *                manjkajoca vrednost ({@code ".."}, {@code "-"} ...) je {@code null}
 */
public record PxFile(
		Map<String, String> metapodatki,
		List<String> stub,
		List<String> heading,
		Map<String, List<String>> vrednosti,
		Map<String, List<String>> kode,
		List<Double> podatki) {

	public List<String> dimenzije() {
		List<String> dimenzije = new ArrayList<>(stub);
		dimenzije.addAll(heading);
		return List.copyOf(dimenzije);
	}

	/** Indeksi kategorij morajo biti podani v vrstnem redu {@link #dimenzije()}. */
	public Double vrednost(int... indeksi) {
		List<String> dimenzije = dimenzije();
		if (indeksi.length != dimenzije.size()) {
			throw new IllegalArgumentException(
					"Pricakovanih " + dimenzije.size() + " indeksov, podanih " + indeksi.length);
		}
		int odmik = 0;
		for (int i = 0; i < indeksi.length; i++) {
			int velikost = vrednosti.get(dimenzije.get(i)).size();
			if (indeksi[i] < 0 || indeksi[i] >= velikost) {
				throw new IndexOutOfBoundsException(dimenzije.get(i) + ": indeks " + indeksi[i]);
			}
			odmik = odmik * velikost + indeksi[i];
		}
		return podatki.get(odmik);
	}
}
