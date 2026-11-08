package si.um.feri.sportsync.llm;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import si.um.feri.sportsync.llm.F1Podatki.Ekipa;

/** REST za nalogo 4: seznam ekip za dropdown in spored izbrane ekipe s komentarjem LLM. */
@RestController
@RequestMapping("/api/llm/f1")
@ConditionalOnProperty(name = "llm.enabled", havingValue = "true")
public class F1SporedController {

	private static final Logger log = LoggerFactory.getLogger(F1SporedController.class);

	private final F1SporedService storitev;

	public F1SporedController(F1SporedService storitev) {
		this.storitev = storitev;
	}

	@GetMapping("/ekipe")
	public List<Ekipa> ekipe(@RequestParam int sezona) {
		return storitev.ekipe(sezona);
	}

	@PostMapping("/spored")
	public F1SporedOdgovor spored(@RequestBody SporedZahtevek zahtevek) {
		return storitev.spored(zahtevek);
	}

	@ExceptionHandler(NeveljavenZahtevekException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public Map<String, String> neveljavenZahtevek(NeveljavenZahtevekException e) {
		return Map.of("napaka", e.getMessage());
	}

	@ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
			MissingServletRequestParameterException.class })
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public Map<String, String> neberljivZahtevek(Exception e) {
		return Map.of("napaka", "Zahtevek ni veljaven (preverite obliko datuma YYYY-MM-DD in stevilske parametre).");
	}

	@ExceptionHandler(ZunanjaStoritevException.class)
	@ResponseStatus(HttpStatus.BAD_GATEWAY)
	public Map<String, String> zunanjaStoritev(ZunanjaStoritevException e) {
		log.warn("Zunanja storitev: {}", e.getMessage());
		return Map.of("napaka", e.getMessage());
	}

	@ExceptionHandler(LlmNiNastavljenException.class)
	@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
	public Map<String, String> llmNiNastavljen(LlmNiNastavljenException e) {
		return Map.of("napaka", e.getMessage());
	}
}
