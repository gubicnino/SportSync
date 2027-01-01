package si.um.feri.sportsync.viri;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Stanje zunanjih virov, rocno osvezevanje ter zadnja vsebina scrapinga in novic. */
@RestController
@RequestMapping("/api")
@Profile("web")
public class ViriController {

	private final VirRepozitorij viri;
	private final OsvezevanjeService osvezevanje;

	public ViriController(VirRepozitorij viri, OsvezevanjeService osvezevanje) {
		this.viri = viri;
		this.osvezevanje = osvezevanje;
	}

	@GetMapping("/viri")
	public List<Map<String, Object>> viri() {
		return Arrays.stream(Vir.values()).map(this::opis).toList();
	}

	@PostMapping("/viri/{vir}/osvezi")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public Map<String, Object> osvezi(@PathVariable Vir vir) {
		return Map.of("zagnano", osvezevanje.osvezi(vir));
	}

	@GetMapping(path = "/f1", produces = MediaType.APPLICATION_JSON_VALUE)
	public String f1() {
		return vsebina(Vir.FORMULA1, "{\"vozniki\":[],\"mostva\":[],\"proge\":[]}");
	}

	@GetMapping(path = "/f2f3", produces = MediaType.APPLICATION_JSON_VALUE)
	public String f2f3() {
		return vsebina(Vir.FORMULA23, "{}");
	}

	@GetMapping(path = "/novice", produces = MediaType.APPLICATION_JSON_VALUE)
	public String novice() {
		return vsebina(Vir.BBC, "[]");
	}

	private String vsebina(Vir vir, String prazno) {
		return viri.findById(vir).map(VirEntiteta::getVsebina).orElse(prazno);
	}

	private Map<String, Object> opis(Vir v) {
		VirEntiteta stanje = viri.findById(v).orElseGet(() -> new VirEntiteta(v));
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("id", v.name());
		m.put("naziv", v.naziv());
		m.put("tehnologija", v.tehnologija());
		m.put("url", v.url());
		m.put("intervalMin", osvezevanje.interval(v).toMinutes());
		m.put("vTeku", osvezevanje.jeVTeku(v));
		m.put("osvezeno", stanje.getOsvezeno());
		m.put("opis", stanje.getOpis());
		m.put("napaka", stanje.getNapaka());
		return m;
	}
}
