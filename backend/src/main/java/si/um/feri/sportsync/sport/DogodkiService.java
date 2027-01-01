package si.um.feri.sportsync.sport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import si.um.feri.sportsync.sport.DogodekSprememba.Vrsta;
import si.um.feri.sportsync.xmljson.DataLinker;
import si.um.feri.sportsync.xmljson.XmlLoader;
import si.um.feri.sportsync.xmljson.XmlLoader.XmlPodatki;
import si.um.feri.sportsync.xmljson.model.Dogodek;
import si.um.feri.sportsync.xmljson.model.Ekipa;
import si.um.feri.sportsync.xmljson.model.EventStatus;
import si.um.feri.sportsync.xmljson.model.EventType;
import si.um.feri.sportsync.xmljson.model.Sport;
import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;

/**
 * Edino mesto, ki spreminja dogodke v bazi: zdruzevanje podatkov iz zunanjih virov ter rocno
 * dodajanje, urejanje, brisanje in uvoz. Spremembe objavi na event bus ({@link DogodekSprememba}).
 */
@Service
@Profile("web")
public class DogodkiService {

	/** Dogodki s to predpono so uporabnikovi ({@code rocno:<id uporabnika>:...}); ostale vzdrzujejo zunanji viri in se jih ne da urejati. */
	public static final String ROCNI = "rocno:";
	/** Starejsi dogodki ob zamujenem osvezevanju ne sprozijo vec obvestil. */
	private static final int NAJVEC_DNI_ZA_OBVESTILO = 2;

	private final EkipaRepozitorij ekipe;
	private final DogodekRepozitorij dogodki;
	private final ApplicationEventPublisher vodilo;
	private final Path mapaPodatkov;
	private final Clock ura = Clock.systemUTC();

	public DogodkiService(EkipaRepozitorij ekipe, DogodekRepozitorij dogodki, ApplicationEventPublisher vodilo,
			@Value("${xmljson.data-dir:data}") String mapaPodatkov) {
		this.ekipe = ekipe;
		this.dogodki = dogodki;
		this.vodilo = vodilo;
		this.mapaPodatkov = Path.of(mapaPodatkov);
	}

	public static boolean jeRocni(String id) {
		return id.startsWith(ROCNI);
	}

	/** Predpona ID-jev dogodkov, ki jih je dodal ta uporabnik. */
	public static String predpona(long uporabnik) {
		return ROCNI + uporabnik + ":";
	}

	// ---------------------------------------------------------------- podatki iz zunanjih virov

	/** Shrani nove in spremenjene zapise; vrne stevilo sprememb. */
	public int zdruzi(Collection<Ekipa> noveEkipe, Collection<Dogodek> noviDogodki) {
		ekipe.saveAll(noveEkipe.stream().map(EkipaEntiteta::new).toList());

		Map<String, Dogodek> prej = dogodki.findAllById(noviDogodki.stream().map(Dogodek::id).toList()).stream()
				.map(DogodekEntiteta::zapis)
				.collect(Collectors.toMap(Dogodek::id, Function.identity()));
		List<Dogodek> spremenjeni = noviDogodki.stream().filter(d -> !d.equals(prej.get(d.id()))).toList();
		dogodki.saveAll(spremenjeni.stream().map(DogodekEntiteta::new).toList());

		LocalDate meja = LocalDate.now(ura).minusDays(NAJVEC_DNI_ZA_OBVESTILO);
		for (Dogodek d : spremenjeni) {
			Dogodek star = prej.get(d.id());
			if (star == null || d.datum().isBefore(meja)) {
				continue; // prvi uvoz ali stara zgodovina
			}
			if (d.status() == EventStatus.FINISHED && star.status() != EventStatus.FINISHED) {
				objavi(Vrsta.KONCAN, d);
			} else if (!d.datum().equals(star.datum()) || !java.util.Objects.equals(d.ura(), star.ura())) {
				objavi(Vrsta.PRESTAVLJEN, d);
			}
		}
		return spremenjeni.size();
	}

	// ---------------------------------------------------------------- rocni dogodki

	public PovezanDogodek dodaj(long uporabnik, Dogodek vnos) {
		return shrani(predpona(uporabnik) + UUID.randomUUID().toString().substring(0, 8), vnos, Vrsta.DODAN);
	}

	public PovezanDogodek uredi(long uporabnik, String id, Dogodek vnos) {
		Dogodek star = rocni(uporabnik, id);
		boolean pravkarKoncan = vnos.status() == EventStatus.FINISHED && star.status() != EventStatus.FINISHED;
		return shrani(id, vnos, pravkarKoncan ? Vrsta.KONCAN : Vrsta.UREJEN);
	}

	public void izbrisi(long uporabnik, String id) {
		Dogodek d = rocni(uporabnik, id);
		dogodki.deleteById(id);
		objavi(Vrsta.IZBRISAN, d);
	}

	private Dogodek rocni(long uporabnik, String id) {
		if (jeRocni(id) && !id.startsWith(predpona(uporabnik))) {
			throw new NoSuchElementException("Dogodek '" + id + "' ne obstaja."); // tudi ce je od drugega uporabnika
		}
		Dogodek d = dogodki.findById(id).map(DogodekEntiteta::zapis)
				.orElseThrow(() -> new NoSuchElementException("Dogodek '" + id + "' ne obstaja."));
		if (!jeRocni(id)) {
			throw new IllegalArgumentException("Dogodka iz zunanjega vira ni mogoce spreminjati.");
		}
		return d;
	}

	private PovezanDogodek shrani(String id, Dogodek v, Vrsta vrsta) {
		if (v.sport() == null || v.datum() == null) {
			throw new IllegalArgumentException("Sport in datum sta obvezna.");
		}
		String domaci = prazno(v.domaciId());
		String gostje = prazno(v.gostjeId());
		String naslov = prazno(v.naslov());
		if (naslov == null && (domaci == null || gostje == null)) {
			throw new IllegalArgumentException("Vpisite naslov ali izberite obe ekipi.");
		}
		if (domaci != null && domaci.equals(gostje)) {
			throw new IllegalArgumentException("Ekipa ne more igrati sama s sabo.");
		}
		if (negativen(v.rezultatDomaci()) || negativen(v.rezultatGostje())) {
			throw new IllegalArgumentException("Rezultat ne more biti negativen.");
		}
		if ((naslov != null && naslov.length() > 200)) {
			throw new IllegalArgumentException("Naslov je predolg (najvec 200 znakov).");
		}
		Dogodek d = new Dogodek(id, v.sport(),
				v.tip() != null ? v.tip() : v.sport() == Sport.F1 ? EventType.F1_RACE : EventType.MATCH,
				prazno(v.tekmovanje()) != null ? v.tekmovanje().strip() : "Moji dogodki",
				naslov, v.datum(), v.ura(), prazno(v.prizorisce()),
				v.status() != null ? v.status() : EventStatus.SCHEDULED,
				domaci, gostje, v.rezultatDomaci(), v.rezultatGostje(), prazno(v.zmagovalec()));
		dogodki.save(new DogodekEntiteta(d));
		return objavi(vrsta, d);
	}

	// ---------------------------------------------------------------- uvoz XML (oblika iz naloge 1)

	/** Prebere datoteko v obliki {@code dogodki.xml}; ponovni uvoz iste datoteke dogodke posodobi. */
	public int uvozi(long uporabnik, byte[] xml) {
		Path zacasna = null;
		try {
			zacasna = Files.createTempFile("sportsync-uvoz", ".xml");
			Files.write(zacasna, xml);
			List<Dogodek> prebrani = preberiXml(zacasna);
			if (prebrani.isEmpty()) {
				throw new IllegalArgumentException("Datoteka ne vsebuje dogodkov.");
			}
			for (Dogodek d : prebrani) {
				if (d.id() == null || d.sport() == null || d.datum() == null) {
					throw new IllegalArgumentException("Vsak dogodek mora imeti id, sport in datum.");
				}
			}
			List<DogodekEntiteta> uvozeni = new ArrayList<>();
			for (Dogodek d : prebrani) {
				uvozeni.add(new DogodekEntiteta(new Dogodek(
						// izvozeni dogodki ze imajo predpono, morda od drugega uporabnika
						predpona(uporabnik) + d.id().replaceFirst("^" + ROCNI + "(\\d+:)?", ""), d.sport(), d.tip(),
						d.tekmovanje(), d.naslov(), d.datum(), d.ura(), d.prizorisce(), d.status(),
						najdiEkipo(d.domaciId()), najdiEkipo(d.gostjeId()),
						d.rezultatDomaci(), d.rezultatGostje(), d.zmagovalec())));
			}
			dogodki.saveAll(uvozeni);
			return uvozeni.size();
		} catch (IOException e) {
			throw new UncheckedIOException("Uvoza ni bilo mogoce shraniti.", e);
		} finally {
			if (zacasna != null) {
				zacasna.toFile().delete();
			}
		}
	}

	/**
	 * XML iz naloge 1 uporablja svoje ID-je ekip (npr. {@code fd:57}). Ekipo poisce v {@code ekipe.xml}
	 * in vrne ID ekipe z istim imenom v bazi; ce je ni, jo doda.
	 */
	public String najdiEkipo(String id) {
		if (id == null || ekipe.existsById(id)) {
			return id;
		}
		Ekipa izXml = new XmlLoader().nalozi(mapaPodatkov).ekipe().stream()
				.filter(e -> e.id().equals(id)).findFirst().orElse(null);
		if (izXml == null) {
			throw new IllegalArgumentException("Ekipa z ID '" + id + "' ne obstaja.");
		}
		List<EkipaEntiteta> istiSport = ekipe.findAll().stream().filter(e -> e.getSport() == izXml.sport()).toList();
		return istiSport.stream().filter(e -> e.getIme().equalsIgnoreCase(izXml.ime())).findFirst()
				// "FC Bayern München" in "Bayern Munich": dovolj je ista prva beseda brez "FC"
				.or(() -> istiSport.stream()
						.filter(e -> prvaBeseda(e.getIme()).equalsIgnoreCase(prvaBeseda(izXml.ime()))).findFirst())
				.map(EkipaEntiteta::getId)
				.orElseGet(() -> ekipe.save(new EkipaEntiteta(izXml)).getId());
	}

	// ----------------------------------------------------------------

	private PovezanDogodek objavi(Vrsta vrsta, Dogodek d) {
		Map<String, Ekipa> nastopajoci = new LinkedHashMap<>();
		for (String id : new String[] { d.domaciId(), d.gostjeId() }) {
			if (id != null) {
				ekipe.findById(id).ifPresent(e -> nastopajoci.put(id, e.zapis()));
			}
		}
		PovezanDogodek povezan = new DataLinker()
				.povezi(new XmlPodatki(List.copyOf(nastopajoci.values()), List.of(d), List.of())).dogodki().get(0);
		vodilo.publishEvent(new DogodekSprememba(vrsta, povezan));
		return povezan;
	}

	private static List<Dogodek> preberiXml(Path datoteka) {
		try {
			return new XmlLoader().naloziDogodke(datoteka);
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("Datoteka ni v obliki dogodki.xml (neveljaven XML ali neznana polja).", e);
		}
	}

	private static String prvaBeseda(String ime) {
		return ime.replaceFirst("^FC ", "").split(" ")[0];
	}

	private static String prazno(String s) {
		return s == null || s.isBlank() ? null : s.strip();
	}

	private static boolean negativen(Integer n) {
		return n != null && n < 0;
	}
}
