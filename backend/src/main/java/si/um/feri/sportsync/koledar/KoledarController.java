package si.um.feri.sportsync.koledar;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.NoSuchElementException;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import si.um.feri.sportsync.sport.SkupniPodatki;
import si.um.feri.sportsync.uporabnik.UporabnikRepozitorij;

/** Osebni koledar ICS; generira se ob vsakem zahtevku, zato je vedno azuren. */
@RestController
@Profile("web")
public class KoledarController {

	private static final int DNI_NAZAJ = 30;

	private final UporabnikRepozitorij uporabniki;
	private final SkupniPodatki podatki;

	public KoledarController(UporabnikRepozitorij uporabniki, SkupniPodatki podatki) {
		this.uporabniki = uporabniki;
		this.podatki = podatki;
	}

	@GetMapping(path = "/calendar/{zeton}.ics", produces = "text/calendar;charset=UTF-8")
	public String koledar(@PathVariable String zeton) {
		var u = uporabniki.findByZeton(zeton).orElseThrow(() -> new NoSuchElementException("Koledar ne obstaja."));
		LocalDate od = LocalDate.now(ZoneOffset.UTC).minusDays(DNI_NAZAJ);
		var dogodki = podatki.vsi().dogodki().stream()
				.filter(d -> d.datum() != null && !d.datum().isBefore(od) && u.spremlja(d))
				.toList();
		return Ics.koledar(u.getIme(), dogodki, Instant.now());
	}
}
