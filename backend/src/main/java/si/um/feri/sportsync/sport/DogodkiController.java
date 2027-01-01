package si.um.feri.sportsync.sport;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import org.springframework.context.annotation.Profile;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import si.um.feri.sportsync.uporabnik.UporabnikRepozitorij;
import si.um.feri.sportsync.xmljson.Exporter;
import si.um.feri.sportsync.xmljson.filter.EventFilter;
import si.um.feri.sportsync.xmljson.filter.FilterKriteriji;
import si.um.feri.sportsync.xmljson.model.Dogodek;
import si.um.feri.sportsync.xmljson.model.EventStatus;
import si.um.feri.sportsync.xmljson.model.Sport;
import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;

/**
 * Dodajanje, urejanje, brisanje, uvoz in izvoz dogodkov. Iskanje gre prek gRPC
 * ({@code /api/grpc/dogodki}).
 */
@RestController
@RequestMapping("/api/dogodki")
@Profile("web")
public class DogodkiController {

	private final DogodkiService storitev;
	private final SkupniPodatki podatki;
	private final UporabnikRepozitorij uporabniki;

	public DogodkiController(DogodkiService storitev, SkupniPodatki podatki, UporabnikRepozitorij uporabniki) {
		this.storitev = storitev;
		this.podatki = podatki;
		this.uporabniki = uporabniki;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public PovezanDogodek dodaj(@RequestBody Dogodek vnos) {
		return storitev.dodaj(vnos);
	}

	@PutMapping("/{id}")
	public PovezanDogodek uredi(@PathVariable String id, @RequestBody Dogodek vnos) {
		return storitev.uredi(id, vnos);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void izbrisi(@PathVariable String id) {
		storitev.izbrisi(id);
	}

	@PostMapping("/uvoz")
	public Map<String, Integer> uvozi(@RequestParam MultipartFile datoteka) throws IOException {
		return Map.of("uvozenih", storitev.uvozi(datoteka.getBytes()));
	}

	/** Filter in zapis v XML/JSON sta ista kot v nalogi 1; z {@code uporabnik} se izvozi samo njegov urnik. */
	@GetMapping("/izvoz")
	public ResponseEntity<byte[]> izvozi(
			@RequestParam(defaultValue = "json") String oblika,
			@RequestParam(required = false) Long uporabnik,
			@RequestParam(required = false) Sport sport,
			@RequestParam(required = false) String ekipa,
			@RequestParam(required = false) EventStatus status,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate od,
			@RequestParam(name = "do", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate doDatuma,
			@RequestParam(defaultValue = "") String iskanje) {
		String ekipaId = ekipa == null || ekipa.isBlank() ? null : ekipa;
		String iskano = iskanje.strip().toLowerCase(java.util.Locale.ROOT);
		var u = uporabnik == null ? null : uporabniki.findById(uporabnik)
				.orElseThrow(() -> new NoSuchElementException("Uporabnik ne obstaja."));
		List<PovezanDogodek> dogodki = EventFilter
				.filtriraj(podatki.vsi(), new FilterKriteriji(sport, ekipaId, null, status, od, doDatuma, null)).stream()
				.filter(d -> u == null || u.spremlja(d))
				.filter(d -> (d.naslov() + " " + d.tekmovanje() + " " + d.prizorisce())
						.toLowerCase(java.util.Locale.ROOT).contains(iskano))
				.toList();
		boolean xml = oblika.equalsIgnoreCase("xml");
		if (!xml && !oblika.equalsIgnoreCase("json")) {
			throw new IllegalArgumentException("Oblika mora biti xml ali json.");
		}
		return ResponseEntity.ok()
				.contentType(xml ? MediaType.APPLICATION_XML : MediaType.APPLICATION_JSON)
				.header(HttpHeaders.CONTENT_DISPOSITION,
						"attachment; filename=\"sportsync-dogodki." + (xml ? "xml" : "json") + "\"")
				.body(xml ? new Exporter().xml(dogodki) : new Exporter().json(dogodki));
	}
}
