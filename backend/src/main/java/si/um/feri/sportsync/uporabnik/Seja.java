package si.um.feri.sportsync.uporabnik;

import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Kdo je prijavljen. V seji je samo ID uporabnika; kot prestreznik zavrne zahtevke brez prijave
 * (poti so dolocene v {@code WebConfig}).
 */
@Component
@Profile("web")
public class Seja implements HandlerInterceptor {

	private static final String KLJUC = "uporabnikId";

	/** Sporocilo na event busu: seja je koncana, odprti tokovi te seje se morajo zapreti. */
	public record SejaKoncana(String id) {
	}

	/** Odgovor 401. */
	public static class NiPrijave extends RuntimeException {
		public NiPrijave(String sporocilo) {
			super(sporocilo);
		}
	}

	private final UporabnikRepozitorij uporabniki;
	private final ApplicationEventPublisher vodilo;

	public Seja(UporabnikRepozitorij uporabniki, ApplicationEventPublisher vodilo) {
		this.vodilo = vodilo;
		this.uporabniki = uporabniki;
	}

	public Optional<UporabnikEntiteta> prijavljen() {
		Object id = RequestContextHolder.currentRequestAttributes().getAttribute(KLJUC, RequestAttributes.SCOPE_SESSION);
		return id == null ? Optional.empty() : uporabniki.findById((Long) id);
	}

	public UporabnikEntiteta uporabnik() {
		return prijavljen().orElseThrow(() -> new NiPrijave("Za to se morate prijaviti."));
	}

	/** Ob prijavi vedno nova seja, da stare (morda podtaknjene) ni mogoce uporabiti. */
	void zacni(HttpServletRequest zahtevek, UporabnikEntiteta u) {
		koncaj(zahtevek);
		zahtevek.getSession(true).setAttribute(KLJUC, u.getId());
	}

	void koncaj(HttpServletRequest zahtevek) {
		HttpSession seja = zahtevek.getSession(false);
		if (seja != null) {
			String id = seja.getId();
			seja.invalidate();
			vodilo.publishEvent(new SejaKoncana(id));
		}
	}

	@Override
	public boolean preHandle(HttpServletRequest zahtevek, HttpServletResponse odgovor, Object obdelovalec) {
		// zakljucek SSE toka je nov prehod istega, ze preverjenega zahtevka
		if (zahtevek.getDispatcherType() == DispatcherType.REQUEST) {
			uporabnik();
		}
		return true;
	}
}
