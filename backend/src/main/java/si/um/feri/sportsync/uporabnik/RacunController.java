package si.um.feri.sportsync.uporabnik;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import si.um.feri.sportsync.obvestila.ObvestiloRepozitorij;
import si.um.feri.sportsync.sport.DogodekRepozitorij;
import si.um.feri.sportsync.sport.DogodkiService;
import si.um.feri.sportsync.sport.EkipaRepozitorij;
import si.um.feri.sportsync.sport.SkupniPodatki;
import si.um.feri.sportsync.xmljson.model.Sport;
import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;

/**
 * Registracija, prijava in odjava ter sporti in ekipe prijavljenega uporabnika. Geslo je shranjeno
 * kot BCrypt, prijava pa velja, dokler traja seja (piskotek).
 */
@RestController
@RequestMapping("/api/racun")
@Profile("web")
public class RacunController {

	public record Prijava(String ime, String geslo) {
	}

	public record Izbira(Set<Sport> sporti, Set<String> ekipe) {
	}

	private static final int NAJKRAJSE_GESLO = 8;
	/** BCrypt uporabi najvec 72 bajtov. */
	private static final int NAJDALJSE_GESLO = 72;

	private final PasswordEncoder gesla = new BCryptPasswordEncoder();
	private final Seja seja;
	private final UporabnikRepozitorij uporabniki;
	private final ObvestiloRepozitorij obvestila;
	private final DogodekRepozitorij dogodki;
	private final SkupniPodatki podatki;
	private final EkipaRepozitorij ekipe;

	public RacunController(Seja seja, UporabnikRepozitorij uporabniki, ObvestiloRepozitorij obvestila,
			DogodekRepozitorij dogodki, SkupniPodatki podatki, EkipaRepozitorij ekipe) {
		this.seja = seja;
		this.uporabniki = uporabniki;
		this.obvestila = obvestila;
		this.dogodki = dogodki;
		this.podatki = podatki;
		this.ekipe = ekipe;
	}

	/** Prijavljeni uporabnik ali 204, ce prijave ni. */
	@GetMapping
	public ResponseEntity<UporabnikEntiteta> jaz() {
		return seja.prijavljen().map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
	}

	/** Racun brez gesla (iz casa pred prijavo) prevzame, kdor se prvi registrira z njegovim imenom. */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public synchronized UporabnikEntiteta registriraj(@RequestBody Prijava vnos, HttpServletRequest zahtevek) {
		String ime = vnos.ime() == null ? "" : vnos.ime().strip();
		if (ime.isEmpty() || ime.length() > 50) {
			throw new IllegalArgumentException("Ime je obvezno (najvec 50 znakov).");
		}
		if (vnos.geslo() == null || vnos.geslo().length() < NAJKRAJSE_GESLO) {
			throw new IllegalArgumentException("Geslo mora imeti vsaj " + NAJKRAJSE_GESLO + " znakov.");
		}
		if (predolgo(vnos.geslo())) {
			throw new IllegalArgumentException("Geslo je predolgo (najvec " + NAJDALJSE_GESLO + " znakov).");
		}
		UporabnikEntiteta u = uporabniki.findFirstByImeIgnoreCase(ime).orElseGet(UporabnikEntiteta::new);
		if (u.getGeslo() != null) {
			throw new IllegalArgumentException("Ime je ze zasedeno. Izberite drugo ali se prijavite.");
		}
		u.setIme(ime);
		u.novZeton(); // naslov koledarja iz casa brez gesla ne velja vec
		u.setGeslo(gesla.encode(vnos.geslo()));
		u = uporabniki.save(u);
		seja.zacni(zahtevek, u);
		return u;
	}

	@PostMapping("/prijava")
	public UporabnikEntiteta prijavi(@RequestBody Prijava vnos, HttpServletRequest zahtevek) {
		String geslo = vnos.geslo() == null ? "" : vnos.geslo();
		UporabnikEntiteta u = uporabniki.findFirstByImeIgnoreCase(vnos.ime() == null ? "" : vnos.ime().strip())
				.filter(x -> x.getGeslo() != null && !predolgo(geslo) && gesla.matches(geslo, x.getGeslo()))
				.orElseThrow(() -> new Seja.NiPrijave("Ime ali geslo ni pravilno."));
		seja.zacni(zahtevek, u);
		return u;
	}

	@PostMapping("/odjava")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void odjavi(HttpServletRequest zahtevek) {
		seja.koncaj(zahtevek);
	}

	@PutMapping("/izbira")
	public UporabnikEntiteta izberi(@RequestBody Izbira vnos) {
		return shrani(seja.uporabnik(), vnos);
	}

	@DeleteMapping
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void izbrisi(HttpServletRequest zahtevek) {
		UporabnikEntiteta u = seja.uporabnik();
		obvestila.deleteAll(obvestila.findByUporabnikIdOrderByIdDesc(u.getId()));
		dogodki.deleteAll(dogodki.findByIdStartingWith(DogodkiService.predpona(u.getId())));
		uporabniki.delete(u);
		seja.koncaj(zahtevek);
	}

	/** Prihajajoci dogodki, ki jih uporabnik spremlja. */
	@GetMapping("/dogodki")
	public List<PovezanDogodek> dogodki() {
		UporabnikEntiteta u = seja.uporabnik();
		LocalDate danes = LocalDate.now(ZoneOffset.UTC);
		return podatki.vsi().dogodki().stream()
				.filter(d -> d.datum() != null && !d.datum().isBefore(danes) && u.spremlja(d))
				.sorted(Comparator.comparing(PovezanDogodek::datum)
						.thenComparing(PovezanDogodek::ura, Comparator.nullsLast(Comparator.naturalOrder())))
				.limit(50)
				.toList();
	}

	private static boolean predolgo(String geslo) {
		return geslo.getBytes(StandardCharsets.UTF_8).length > NAJDALJSE_GESLO;
	}

	UporabnikEntiteta shrani(UporabnikEntiteta u, Izbira vnos) {
		if (vnos.sporti() == null || vnos.sporti().isEmpty()) {
			throw new IllegalArgumentException("Izberite vsaj en sport.");
		}
		// ekipe iz odstranjenih sportov odpadejo; sport brez izbrane ekipe se spremlja v celoti
		Set<String> izbraneEkipe = new LinkedHashSet<>();
		Set<Sport> celi = new LinkedHashSet<>(vnos.sporti());
		for (var e : ekipe.findAllById(vnos.ekipe() == null ? Set.of() : vnos.ekipe())) {
			if (vnos.sporti().contains(e.getSport())) {
				izbraneEkipe.add(e.getId());
				celi.remove(e.getSport());
			}
		}
		u.setSporti(new LinkedHashSet<>(vnos.sporti()));
		u.setCeliSporti(celi);
		u.setEkipe(izbraneEkipe);
		return uporabniki.save(u);
	}
}
