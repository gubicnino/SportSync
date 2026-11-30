package si.um.feri.sportsync.pipe;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST most za stran {@code pipe/index.html}: brskalnik ne more do poimenovane cevi, zato ta
 * kontroler zahtevek posreduje C# strezniku prek {@link StatistikaService} in vrne JSON.
 */
@RestController
@RequestMapping("/api/pipe")
@ConditionalOnProperty(name = "pipe.enabled", havingValue = "true")
public class PipeMostController {

	private final StatistikaService storitev;

	public PipeMostController(StatistikaService storitev) {
		this.storitev = storitev;
	}

	@GetMapping("/stanje")
	public Map<String, Object> stanje() {
		return storitev.stanje();
	}

	@GetMapping("/tekmovanja")
	public List<Map<String, Object>> tekmovanja() {
		return storitev.tekmovanja();
	}

	@GetMapping("/lestvica")
	public Map<String, Object> lestvica(@RequestParam String tekmovanje) {
		return json(storitev.lestvica(tekmovanje));
	}

	@GetMapping("/ekipe/{id}")
	public Map<String, Object> ekipa(@PathVariable String id) {
		return json(storitev.statistikaEkipe(id));
	}

	@ExceptionHandler(CevException.class)
	ResponseEntity<Map<String, Object>> napakaCevi(CevException e) {
		HttpStatus status;
		if (e instanceof CevException.Nedosegljiva) {
			status = HttpStatus.SERVICE_UNAVAILABLE;
		} else if (e instanceof CevException.CasovnaOmejitev) {
			status = HttpStatus.GATEWAY_TIMEOUT;
		} else if (e instanceof CevException.NapakaStreznika s && s.koda().equals("NEVELJAVEN_ZAHTEVEK")) {
			status = HttpStatus.BAD_REQUEST;
		} else {
			status = HttpStatus.BAD_GATEWAY;
		}
		Map<String, Object> telo = new LinkedHashMap<>();
		telo.put("napaka", e.getMessage());
		telo.put("vrsta", e.getClass().getSimpleName());
		if (e instanceof CevException.NapakaStreznika s) {
			telo.put("koda", s.koda());
		}
		return ResponseEntity.status(status).body(telo);
	}

	@ExceptionHandler(IllegalArgumentException.class)
	ResponseEntity<Map<String, String>> neveljavenParameter(IllegalArgumentException e) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("napaka", e.getMessage()));
	}

	private static Map<String, Object> json(StatistikaService.Rezultat r) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("podatki", r.podatki());
		m.put("izPredpomnilnika", r.izPredpomnilnika());
		m.put("opozorilo", r.opozorilo());
		m.put("izracunano", r.izracunano().toString());
		m.put("meritve", r.meritve());
		return m;
	}
}
