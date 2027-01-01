package si.um.feri.sportsync.obvestila;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import si.um.feri.sportsync.obvestila.ObvestilaPoslusalec.NovoObvestilo;
import si.um.feri.sportsync.sport.DogodekSprememba;
import si.um.feri.sportsync.viri.VirOsvezen;

/**
 * Poslusalec event busa, ki vsa sporocila posreduje odprtim brskalnikom (Server-Sent Events) in
 * hrani zadnjih nekaj za prikaz. Poleg tega vrne shranjena obvestila uporabnika.
 */
@RestController
@RequestMapping("/api")
@Profile("web")
public class TokController {

	public record Sporocilo(String vrsta, Instant cas, Object podatki) {
	}

	private static final int ZGODOVINA = 50;

	private final ObvestiloRepozitorij obvestila;
	private final List<SseEmitter> odjemalci = new CopyOnWriteArrayList<>();
	private final Deque<Sporocilo> zadnja = new ArrayDeque<>();

	public TokController(ObvestiloRepozitorij obvestila) {
		this.obvestila = obvestila;
	}

	@GetMapping(path = "/tok", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter tok() throws IOException {
		SseEmitter e = new SseEmitter(0L);
		e.onCompletion(() -> odjemalci.remove(e));
		e.onTimeout(() -> odjemalci.remove(e));
		e.onError(x -> odjemalci.remove(e));
		e.send(SseEmitter.event().comment("povezan"));
		odjemalci.add(e);
		return e;
	}

	@GetMapping("/tok/zadnja")
	public List<Sporocilo> zadnja() {
		synchronized (zadnja) {
			return List.copyOf(zadnja);
		}
	}

	@GetMapping("/obvestila")
	public List<ObvestiloEntiteta> obvestila(@RequestParam Long uporabnik) {
		return obvestila.findByUporabnikIdOrderByIdDesc(uporabnik).stream().limit(50).toList();
	}

	@DeleteMapping("/obvestila")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void pocisti(@RequestParam Long uporabnik) {
		obvestila.deleteAll(obvestila.findByUporabnikIdOrderByIdDesc(uporabnik));
	}

	@EventListener
	public void obDogodku(DogodekSprememba s) {
		poslji("dogodek", Map.of("vrsta", s.vrsta(), "naslov", s.dogodek().naslov(), "id", s.dogodek().id()));
	}

	@EventListener
	public void obViru(VirOsvezen v) {
		poslji("vir", v);
	}

	@EventListener
	public void obObvestilu(NovoObvestilo o) {
		poslji("obvestilo", o);
	}

	private void poslji(String vrsta, Object podatki) {
		Sporocilo sporocilo = new Sporocilo(vrsta, Instant.now(), podatki);
		synchronized (zadnja) {
			zadnja.addFirst(sporocilo);
			if (zadnja.size() > ZGODOVINA) {
				zadnja.removeLast();
			}
		}
		for (SseEmitter e : odjemalci) {
			try {
				e.send(SseEmitter.event().data(sporocilo, MediaType.APPLICATION_JSON));
			} catch (IOException | IllegalStateException x) {
				odjemalci.remove(e);
			}
		}
	}
}
