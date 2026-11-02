package si.um.feri.sportsync.opendata;

import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import si.um.feri.sportsync.opendata.SportActivityOdgovori.PoStarosti;

/**
 * REST dostop do tabele SURS 0887601S. Parametri {@code leto}, {@code spol} in {@code starost}
 * sprejmejo kodo ({@code TOT}, {@code 1} ...) ali oznako ({@code SKUPAJ}, {@code Moški} ...).
 */
@RestController
@RequestMapping("/api/opendata/sport-activity")
@ConditionalOnProperty(name = "opendata.enabled", havingValue = "true")
public class SportActivityController {

	private final SportActivityService storitev;

	public SportActivityController(SportActivityService storitev) {
		this.storitev = storitev;
	}

	/** Brez {@code primerjava}: porazdelitev za izbrano leto; {@code primerjava=leti}: razlika med leti. */
	@GetMapping
	public Object porazdelitev(
			@RequestParam(required = false) String leto,
			@RequestParam(required = false) String spol,
			@RequestParam(required = false) String starost,
			@RequestParam(required = false) String primerjava) {
		if (primerjava == null || primerjava.isBlank()) {
			return storitev.porazdelitev(leto, spol, starost);
		}
		if (!primerjava.equalsIgnoreCase("leti")) {
			throw new NeveljavenFilterException(
					"Neveljavna vrednost parametra 'primerjava': " + primerjava + ". Dovoljeno: leti");
		}
		if (leto != null && !leto.isBlank()) {
			throw new NeveljavenFilterException("Parametra 'leto' in 'primerjava=leti' se izkljucujeta.");
		}
		return storitev.primerjavaLet(spol, starost);
	}

	@GetMapping("/po-starosti")
	public PoStarosti poStarosti(
			@RequestParam(required = false) String leto,
			@RequestParam(required = false) String spol) {
		return storitev.poStarosti(leto, spol);
	}

	@ExceptionHandler(NeveljavenFilterException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public Map<String, String> neveljavenFilter(NeveljavenFilterException e) {
		return Map.of("napaka", e.getMessage());
	}
}
