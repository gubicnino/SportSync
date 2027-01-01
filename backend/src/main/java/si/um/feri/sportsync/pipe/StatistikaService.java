package si.um.feri.sportsync.pipe;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import si.um.feri.sportsync.xmljson.DataLinker;
import si.um.feri.sportsync.xmljson.XmlLoader;
import si.um.feri.sportsync.xmljson.XmlLoader.XmlPodatki;
import si.um.feri.sportsync.xmljson.model.Ekipa;
import si.um.feri.sportsync.xmljson.model.Sport;
import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;
import si.um.feri.sportsync.xmljson.povezava.PovezaniPodatki;
import tools.jackson.databind.JsonNode;

/**
 * Pripravi tekme iz XML podatkov (naloga 1 + {@code rezultati-sezona.xml}) in jih poslje C#
 * strezniku prek cevi. Zadnji uspesen rezultat za vsako tekmovanje/ekipo se hrani, da stran ob
 * izpadu streznika lahko pokaze zadnje znane podatke namesto prazne strani.
 */
public class StatistikaService {

	/** Rezultat za stran: podatki streznika + meritve in podatek, ali gre za zadnji znani rezultat. */
	public record Rezultat(JsonNode podatki, boolean izPredpomnilnika, String opozorilo, Instant izracunano,
			Map<String, Object> meritve) {
	}

	private final PipeOdjemalec odjemalec;
	private final String opisCevi;
	private final Supplier<PovezaniPodatki> vir;
	private final Map<String, Rezultat> zadnji = new ConcurrentHashMap<>();

	public StatistikaService(PipeOdjemalec odjemalec, String opisCevi, Path mapaPodatkov, String dodatneTekme) {
		this(odjemalec, opisCevi, vednoIsti(nalozi(mapaPodatkov, dodatneTekme)));
	}

	/** @param vir od kod so tekme (v profilu {@code web} iz baze); vprasa se ob vsakem zahtevku */
	public StatistikaService(PipeOdjemalec odjemalec, String opisCevi, Supplier<PovezaniPodatki> vir) {
		this.odjemalec = odjemalec;
		this.opisCevi = opisCevi;
		this.vir = vir;
	}

	private static Supplier<PovezaniPodatki> vednoIsti(PovezaniPodatki podatki) {
		return () -> podatki;
	}

	static PovezaniPodatki nalozi(Path mapa, String dodatneTekme) {
		XmlLoader loader = new XmlLoader();
		XmlPodatki osnova = loader.nalozi(mapa);
		var dogodki = new ArrayList<>(osnova.dogodki());
		if (dodatneTekme != null && !dodatneTekme.isBlank() && Files.isRegularFile(mapa.resolve(dodatneTekme))) {
			dogodki.addAll(loader.naloziDogodke(mapa.resolve(dodatneTekme)));
		}
		return new DataLinker().povezi(new XmlPodatki(osnova.ekipe(), dogodki, osnova.uporabniki()));
	}

	/** Tekmovanja z ekipami (nogomet, kosarka), za izbirni seznam na strani. */
	public List<Map<String, Object>> tekmovanja() {
		Map<String, List<PovezanDogodek>> poTekmovanju = ekipneTekme().stream()
				.collect(Collectors.groupingBy(PovezanDogodek::tekmovanje, LinkedHashMap::new, Collectors.toList()));
		List<Map<String, Object>> rezultat = new ArrayList<>();
		poTekmovanju.forEach((ime, tekme) -> {
			var ekipe = tekme.stream()
					.flatMap(t -> java.util.stream.Stream.of(t.domaci(), t.gostje()))
					.filter(Objects::nonNull)
					.collect(Collectors.toMap(Ekipa::id, e -> e, (a, b) -> a, LinkedHashMap::new))
					.values().stream()
					.sorted(Comparator.comparing(Ekipa::ime))
					.map(e -> Map.<String, Object>of("id", e.id(), "ime", e.ime()))
					.toList();
			long odigranih = tekme.stream().filter(t -> t.rezultatDomaci() != null).count();
			rezultat.add(Map.of("ime", ime, "sport", tekme.get(0).sport().name(),
					"tekem", tekme.size(), "odigranih", odigranih, "ekipe", ekipe));
		});
		return rezultat;
	}

	public Rezultat lestvica(String tekmovanje) {
		var tekme = ekipneTekme().stream().filter(t -> t.tekmovanje().equals(tekmovanje)).toList();
		if (tekme.isEmpty()) {
			throw new IllegalArgumentException("Neznano tekmovanje '" + tekmovanje + "'.");
		}
		Map<String, Object> zahtevek = new LinkedHashMap<>();
		zahtevek.put("tekmovanje", tekmovanje);
		zahtevek.put("sport", tekme.get(0).sport().name());
		zahtevek.put("pravila", Map.of("tockeZmaga", 3, "tockeRemi", 1, "tockePoraz", 0, "dolzinaForme", 5));
		zahtevek.put("tekme", tekme.stream().map(StatistikaService::tekma).toList());
		return klici("lestvica:" + tekmovanje, "IZRACUNAJ_LESTVICO", zahtevek);
	}

	public Rezultat statistikaEkipe(String ekipaId) {
		Ekipa ekipa = vir.get().ekipe().get(ekipaId);
		if (ekipa == null || ekipa.sport() == Sport.F1) {
			throw new IllegalArgumentException("Neznana ekipa '" + ekipaId + "'.");
		}
		var tekme = ekipneTekme().stream().filter(t -> t.nastopaEkipa(ekipaId)).toList();
		Map<String, Object> zahtevek = new LinkedHashMap<>();
		zahtevek.put("ekipaId", ekipaId);
		zahtevek.put("sport", ekipa.sport().name());
		zahtevek.put("tekme", tekme.stream().map(StatistikaService::tekma).toList());
		return klici("ekipa:" + ekipaId, "STATISTIKA_EKIPE", zahtevek);
	}

	/** Preverjanje stanja s PING: en sam poskus, nikoli ne vrze izjeme. */
	public Map<String, Object> stanje() {
		Map<String, Object> s = new LinkedHashMap<>();
		s.put("cev", opisCevi);
		try {
			var odgovor = odjemalec.poslji("PING", Map.of(), 1);
			s.put("povezan", true);
			s.put("latencaMs", odgovor.trajanjeSkupajMs());
			s.put("streznik", odgovor.podatki());
		} catch (CevException e) {
			s.put("povezan", false);
			s.put("napaka", e.getMessage());
		}
		return s;
	}

	/**
	 * Poslje zahtevek; ce streznik ni dosegljiv ali ne odgovori pravocasno, vrne zadnji znani
	 * rezultat (ce obstaja). Napake v vsebini zahtevka se vedno posredujejo naprej.
	 */
	private Rezultat klici(String kljuc, String tip, Object zahtevek) {
		try {
			var o = odjemalec.poslji(tip, zahtevek);
			Map<String, Object> meritve = new LinkedHashMap<>();
			meritve.put("poskusov", o.poskusov());
			meritve.put("trajanjeStreznikaMs", o.trajanjeStreznikaMs());
			meritve.put("trajanjeSkupajMs", o.trajanjeSkupajMs());
			meritve.put("poslanihB", o.poslanihB());
			meritve.put("prejetihB", o.prejetihB());
			var r = new Rezultat(o.podatki(), false, null, Instant.now(), meritve);
			zadnji.put(kljuc, r);
			return r;
		} catch (CevException.Nedosegljiva | CevException.CasovnaOmejitev e) {
			Rezultat prej = zadnji.get(kljuc);
			if (prej == null) {
				throw e;
			}
			return new Rezultat(prej.podatki(), true, e.getMessage(), prej.izracunano(), prej.meritve());
		}
	}

	private List<PovezanDogodek> ekipneTekme() {
		return vir.get().dogodki().stream()
				.filter(d -> d.sport() == Sport.FOOTBALL || d.sport() == Sport.BASKETBALL)
				.toList();
	}

	private static Map<String, Object> tekma(PovezanDogodek d) {
		Map<String, Object> t = new LinkedHashMap<>();
		t.put("id", d.id());
		t.put("datum", d.datum() == null ? null : d.datum().toString());
		t.put("status", d.status() == null ? null : d.status().name());
		t.put("domaci", ekipa(d.domaci()));
		t.put("gostje", ekipa(d.gostje()));
		t.put("rezultatDomaci", d.rezultatDomaci());
		t.put("rezultatGostje", d.rezultatGostje());
		return t;
	}

	private static Map<String, Object> ekipa(Ekipa e) {
		if (e == null) {
			return null;
		}
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("id", e.id());
		m.put("ime", e.ime());
		m.put("kratkoIme", e.kratkoIme());
		return m;
	}
}
