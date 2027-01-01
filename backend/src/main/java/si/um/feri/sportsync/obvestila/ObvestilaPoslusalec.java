package si.um.feri.sportsync.obvestila;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import si.um.feri.sportsync.sport.DogodekSprememba;
import si.um.feri.sportsync.uporabnik.UporabnikRepozitorij;
import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;

/**
 * Poslusalec event busa: ob spremembi dogodka vsakemu uporabniku, ki ga spremlja, shrani obvestilo
 * in to objavi naprej na vodilo ({@link NovoObvestilo}).
 */
@Component
@Profile("web")
public class ObvestilaPoslusalec {

	/** Sporocilo na event busu: uporabnik ima novo obvestilo. */
	public record NovoObvestilo(Long uporabnikId, String besedilo) {
	}

	private final UporabnikRepozitorij uporabniki;
	private final ObvestiloRepozitorij obvestila;
	private final ApplicationEventPublisher vodilo;

	public ObvestilaPoslusalec(UporabnikRepozitorij uporabniki, ObvestiloRepozitorij obvestila,
			ApplicationEventPublisher vodilo) {
		this.uporabniki = uporabniki;
		this.obvestila = obvestila;
		this.vodilo = vodilo;
	}

	@Async
	@EventListener
	public void obSpremembi(DogodekSprememba s) {
		String besedilo = besedilo(s);
		if (besedilo == null) {
			return;
		}
		uporabniki.findAll().stream().filter(u -> u.spremlja(s.dogodek())).forEach(u -> {
			obvestila.save(new ObvestiloEntiteta(u.getId(), besedilo));
			vodilo.publishEvent(new NovoObvestilo(u.getId(), besedilo));
		});
	}

	static String besedilo(DogodekSprememba s) {
		PovezanDogodek d = s.dogodek();
		return switch (s.vrsta()) {
			case KONCAN -> "Končano: " + d.naslov()
					+ (d.prikazRezultata().equals("-") ? "" : ", rezultat " + d.prikazRezultata()) + " (" + d.tekmovanje() + ")";
			case PRESTAVLJEN -> "Nov termin: " + d.naslov() + ", " + termin(d);
			case DODAN -> "Nov dogodek: " + d.naslov() + ", " + termin(d);
			case IZBRISAN -> "Odstranjeno: " + d.naslov();
			case UREJEN -> null;
		};
	}

	private static String termin(PovezanDogodek d) {
		return d.datum().getDayOfMonth() + ". " + d.datum().getMonthValue() + ". " + d.datum().getYear()
				+ (d.ura() == null ? "" : " ob " + d.ura() + " UTC");
	}
}
