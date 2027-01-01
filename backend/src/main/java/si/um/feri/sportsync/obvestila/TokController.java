package si.um.feri.sportsync.obvestila;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.servlet.http.HttpSession;
import si.um.feri.sportsync.obvestila.ObvestilaPoslusalec.NovoObvestilo;
import si.um.feri.sportsync.sport.DogodekSprememba;
import si.um.feri.sportsync.sport.DogodkiService;
import si.um.feri.sportsync.uporabnik.Seja;
import si.um.feri.sportsync.uporabnik.Seja.SejaKoncana;
import si.um.feri.sportsync.viri.VirOsvezen;

/**
 * Poslusalec event busa, ki sporocila posreduje odprtim brskalnikom prijavljenih uporabnikov (Server-Sent Events).
 * Poleg tega vrne shranjena obvestila prijavljenega uporabnika.
 */
@RestController
@RequestMapping("/api")
@Profile("web")
public class TokController {

	public record Sporocilo(String vrsta, Instant cas, Object podatki) {
	}

	/** Po tem casu se brskalnik poveze znova in gre spet skozi preverjanje prijave. */
	private static final long TRAJANJE_MS = 60 * 60 * 1000;

	private record Odjemalec(Long uporabnik, String seja, SseEmitter tok) {
	}

	private final ObvestiloRepozitorij obvestila;
	private final Seja seja;
	private final List<Odjemalec> odjemalci = new CopyOnWriteArrayList<>();

	public TokController(ObvestiloRepozitorij obvestila, Seja seja) {
		this.seja = seja;
		this.obvestila = obvestila;
	}

	@GetMapping(path = "/tok", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter tok(HttpSession httpSeja) throws IOException {
		SseEmitter e = new SseEmitter(TRAJANJE_MS);
		Odjemalec o = new Odjemalec(seja.uporabnik().getId(), httpSeja.getId(), e);
		e.onCompletion(() -> odjemalci.remove(o));
		e.onTimeout(e::complete);
		e.onError(x -> odjemalci.remove(o));
		e.send(SseEmitter.event().comment("povezan"));
		odjemalci.add(o);
		return e;
	}

	@GetMapping("/obvestila")
	public List<ObvestiloEntiteta> obvestila() {
		return obvestila.findByUporabnikIdOrderByIdDesc(seja.uporabnik().getId()).stream().limit(50).toList();
	}

	@DeleteMapping("/obvestila")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void pocisti() {
		obvestila.deleteAll(obvestila.findByUporabnikIdOrderByIdDesc(seja.uporabnik().getId()));
	}

	@EventListener
	public void obDogodku(DogodekSprememba s) {
		String id = s.dogodek().id();
		// rocni dogodek vidi samo njegov lastnik
		poslji(u -> !DogodkiService.jeRocni(id) || id.startsWith(DogodkiService.predpona(u)), "dogodek", Map.of("vrsta", s.vrsta(), "naslov", s.dogodek().naslov(), "id", id));
	}

	@EventListener
	public void obViru(VirOsvezen v) {
		poslji(u -> true, "vir", v);
	}

	@EventListener
	public void obObvestilu(NovoObvestilo o) {
		poslji(u -> u.equals(o.uporabnikId()), "obvestilo", o);
	}

	@EventListener
	public void obKoncuSeje(SejaKoncana s) {
		odjemalci.stream().filter(o -> o.seja().equals(s.id())).forEach(o -> o.tok().complete());
	}

	private void poslji(Predicate<Long> komu, String vrsta, Object podatki) {
		Sporocilo sporocilo = new Sporocilo(vrsta, Instant.now(), podatki);
		for (Odjemalec o : odjemalci) {
			if (!komu.test(o.uporabnik())) {
				continue;
			}
			try {
				o.tok().send(SseEmitter.event().data(sporocilo, MediaType.APPLICATION_JSON));
			} catch (IOException | IllegalStateException x) {
				odjemalci.remove(o);
			}
		}
	}
}
