package si.um.feri.sportsync.uporabnik;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import si.um.feri.sportsync.obvestila.ObvestiloRepozitorij;
import si.um.feri.sportsync.sport.EkipaRepozitorij;
import si.um.feri.sportsync.sport.SkupniPodatki;
import si.um.feri.sportsync.xmljson.model.Sport;
import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;

/** Uporabniki (brez gesel, racun se izbere v glavi strani) ter sporti in ekipe, ki jih spremljajo. */
@RestController
@RequestMapping("/api/uporabniki")
@Profile("web")
public class UporabnikController {

	public record Vnos(String ime, Set<Sport> sporti, Set<String> ekipe) {
	}

	private final UporabnikRepozitorij uporabniki;
	private final ObvestiloRepozitorij obvestila;
	private final SkupniPodatki podatki;
	private final EkipaRepozitorij ekipe;

	public UporabnikController(UporabnikRepozitorij uporabniki, ObvestiloRepozitorij obvestila, SkupniPodatki podatki,
			EkipaRepozitorij ekipe) {
		this.uporabniki = uporabniki;
		this.obvestila = obvestila;
		this.podatki = podatki;
		this.ekipe = ekipe;
	}

	@GetMapping
	public List<UporabnikEntiteta> vsi() {
		return uporabniki.findAll();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public UporabnikEntiteta dodaj(@RequestBody Vnos vnos) {
		return shrani(new UporabnikEntiteta(), vnos);
	}

	@PutMapping("/{id}")
	public UporabnikEntiteta uredi(@PathVariable Long id, @RequestBody Vnos vnos) {
		return shrani(najdi(id), vnos);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void izbrisi(@PathVariable Long id) {
		uporabniki.delete(najdi(id));
		obvestila.deleteAll(obvestila.findByUporabnikIdOrderByIdDesc(id));
	}

	/** Prihajajoci dogodki, ki jih uporabnik spremlja. */
	@GetMapping("/{id}/dogodki")
	public List<PovezanDogodek> dogodki(@PathVariable Long id) {
		UporabnikEntiteta u = najdi(id);
		LocalDate danes = LocalDate.now(ZoneOffset.UTC);
		return podatki.vsi().dogodki().stream()
				.filter(d -> d.datum() != null && !d.datum().isBefore(danes) && u.spremlja(d))
				.sorted(Comparator.comparing(PovezanDogodek::datum)
						.thenComparing(PovezanDogodek::ura, Comparator.nullsLast(Comparator.naturalOrder())))
				.limit(50)
				.toList();
	}

	private UporabnikEntiteta najdi(Long id) {
		return uporabniki.findById(id).orElseThrow(() -> new NoSuchElementException("Uporabnik ne obstaja."));
	}

	private UporabnikEntiteta shrani(UporabnikEntiteta u, Vnos vnos) {
		if (vnos.ime() == null || vnos.ime().isBlank() || vnos.ime().length() > 50) {
			throw new IllegalArgumentException("Ime je obvezno (najvec 50 znakov).");
		}
		u.setIme(vnos.ime().strip());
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
