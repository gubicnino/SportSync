package si.um.feri.sportsync.opendata;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimalen razclenjevalnik formata PC-Axis (.px). Datoteka je zaporedje stavkov
 * {@code KLJUC[jezik]("argument")=vrednost;}, ki se konca s {@code DATA=}, za katerim sledijo
 * stevilke v vrstnem redu kartezicnega produkta dimenzij {@code STUB} x {@code HEADING}.
 * Kodna tabela je prebrana iz kljuca {@code CODEPAGE} (SURS uporablja {@code windows-1250}).
 */
public final class PxParser {

	private static final Charset PRIVZETA_KODNA_TABELA = Charset.forName("windows-1250");
	private static final Pattern CODEPAGE = Pattern.compile("CODEPAGE=\"([^\"]+)\"");
	private static final Pattern ZACETEK_PODATKOV = Pattern.compile("(?m)^DATA=");
	private static final Pattern STAVEK =
			Pattern.compile("([A-Z0-9-]+)(\\[[A-Za-z_-]+])?(?:\\(\"([^\"]*)\"\\))?=(.*)", Pattern.DOTALL);

	private PxParser() {
	}

	public static PxFile parse(byte[] vsebina) {
		String besedilo = new String(vsebina, kodnaTabela(vsebina));
		Matcher data = ZACETEK_PODATKOV.matcher(besedilo);
		if (!data.find()) {
			throw new IllegalArgumentException("Datoteka ni v formatu PC-Axis (manjka DATA=).");
		}

		Map<String, List<String>> kljuci = new LinkedHashMap<>();
		Map<String, List<String>> vrednosti = new LinkedHashMap<>();
		Map<String, List<String>> kode = new LinkedHashMap<>();
		for (String stavek : razdeliStavke(besedilo.substring(0, data.start()))) {
			Matcher m = STAVEK.matcher(stavek);
			if (!m.matches() || m.group(2) != null) {
				continue; // neznan zapis ali prevod v drug jezik
			}
			String argument = m.group(3);
			List<String> seznam = seznamVrednosti(m.group(4));
			switch (m.group(1)) {
				case "VALUES" -> vrednosti.put(argument, seznam);
				case "CODES" -> kode.put(argument, seznam);
				default -> {
					if (argument == null) {
						kljuci.put(m.group(1), seznam);
					}
				}
			}
		}

		List<String> stub = obvezen(kljuci, "STUB");
		List<String> heading = obvezen(kljuci, "HEADING");
		List<Double> podatki = stevilke(besedilo.substring(data.end()));

		int pricakovano = 1;
		for (String dimenzija : stub) {
			pricakovano *= steviloKategorij(vrednosti, dimenzija);
		}
		for (String dimenzija : heading) {
			pricakovano *= steviloKategorij(vrednosti, dimenzija);
		}
		if (podatki.size() != pricakovano) {
			throw new IllegalArgumentException(
					"DATA vsebuje " + podatki.size() + " vrednosti, pricakovanih " + pricakovano);
		}

		Map<String, String> metapodatki = new LinkedHashMap<>();
		kljuci.forEach((kljuc, seznam) -> metapodatki.put(kljuc, String.join(",", seznam)));
		return new PxFile(Map.copyOf(metapodatki), stub, heading, Map.copyOf(vrednosti), Map.copyOf(kode),
				podatki);
	}

	private static Charset kodnaTabela(byte[] vsebina) {
		// glava je ASCII, zato jo lahko preberemo s katerokoli 8-bitno kodno tabelo
		Matcher m = CODEPAGE.matcher(new String(vsebina, StandardCharsets.ISO_8859_1));
		if (m.find() && Charset.isSupported(m.group(1))) {
			return Charset.forName(m.group(1));
		}
		return PRIVZETA_KODNA_TABELA;
	}

	/** Razdeli glavo na stavke po {@code ;}, ki ni znotraj narekovajev. */
	private static List<String> razdeliStavke(String glava) {
		List<String> stavki = new ArrayList<>();
		StringBuilder trenutni = new StringBuilder();
		boolean vNarekovajih = false;
		for (char c : glava.toCharArray()) {
			if (c == '"') {
				vNarekovajih = !vNarekovajih;
			}
			if (c == ';' && !vNarekovajih) {
				stavki.add(trenutni.toString().strip());
				trenutni.setLength(0);
			} else {
				trenutni.append(c);
			}
		}
		return stavki;
	}

	/**
	 * {@code "a","b"} je seznam dveh vrednosti; nizi, ki jih loci le prelom vrstice
	 * ({@code "zacetek"\n"konec"}), so en dolg niz. Vrednost brez narekovajev se vrne kot je.
	 */
	static List<String> seznamVrednosti(String zapis) {
		String vrednost = zapis.strip();
		if (!vrednost.startsWith("\"")) {
			return List.of(vrednost);
		}
		List<String> seznam = new ArrayList<>();
		StringBuilder trenutni = null;
		int i = 0;
		while (i < vrednost.length()) {
			char c = vrednost.charAt(i);
			if (c == '"') {
				int konec = vrednost.indexOf('"', i + 1);
				if (konec < 0) {
					throw new IllegalArgumentException("Nezakljucen niz: " + vrednost);
				}
				if (trenutni == null) {
					trenutni = new StringBuilder();
				}
				trenutni.append(vrednost, i + 1, konec);
				i = konec + 1;
			} else {
				if (c == ',' && trenutni != null) {
					seznam.add(trenutni.toString());
					trenutni = null;
				}
				i++;
			}
		}
		if (trenutni != null) {
			seznam.add(trenutni.toString());
		}
		return List.copyOf(seznam);
	}

	private static List<Double> stevilke(String data) {
		int konec = data.indexOf(';');
		String vsebina = konec >= 0 ? data.substring(0, konec) : data;
		// Stream.toList() dovoli null (manjkajoce vrednosti)
		return Arrays.stream(vsebina.strip().split("[\\s,]+"))
				.filter(zeton -> !zeton.isEmpty())
				.map(PxParser::stevilka)
				.toList();
	}

	/** Simboli za manjkajoce podatke ({@code ".."}, {@code "-"}, {@code "N"} ...) postanejo {@code null}. */
	private static Double stevilka(String zeton) {
		try {
			return Double.valueOf(zeton.replace("\"", ""));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static List<String> obvezen(Map<String, List<String>> kljuci, String kljuc) {
		List<String> vrednost = kljuci.get(kljuc);
		if (vrednost == null) {
			throw new IllegalArgumentException("Manjka kljuc " + kljuc);
		}
		return vrednost;
	}

	private static int steviloKategorij(Map<String, List<String>> vrednosti, String dimenzija) {
		List<String> kategorije = vrednosti.get(dimenzija);
		if (kategorije == null) {
			throw new IllegalArgumentException("Manjka VALUES za dimenzijo " + dimenzija);
		}
		return kategorije.size();
	}
}
