package si.um.feri.sportsync.uporabnik;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import si.um.feri.sportsync.sport.DogodkiService;
import si.um.feri.sportsync.viri.Vir;
import si.um.feri.sportsync.viri.VirOsvezen;
import si.um.feri.sportsync.xmljson.XmlLoader;

/**
 * Poslusalec event busa: ko so ekipe prvic prenesene in uporabnikov se ni, uvozi uporabnike iz
 * {@code uporabniki.xml} (naloga 1).
 */
@Component
@Profile("web")
public class ZacetniUporabniki {

	private final UporabnikRepozitorij uporabniki;
	private final DogodkiService dogodki;
	private final Path mapaPodatkov;

	public ZacetniUporabniki(UporabnikRepozitorij uporabniki, DogodkiService dogodki,
			@Value("${xmljson.data-dir:data}") String mapaPodatkov) {
		this.uporabniki = uporabniki;
		this.dogodki = dogodki;
		this.mapaPodatkov = Path.of(mapaPodatkov);
	}

	@EventListener
	public void obOsvezitvi(VirOsvezen dogodek) {
		if (dogodek.vir() != Vir.ESPN || !dogodek.uspeh() || uporabniki.count() > 0) {
			return;
		}
		for (var izXml : new XmlLoader().nalozi(mapaPodatkov).uporabniki()) {
			UporabnikEntiteta u = new UporabnikEntiteta();
			u.setIme(izXml.prikaznoIme());
			u.setF1(izXml.f1());
			izXml.seznamNarocnin().forEach(n -> u.getEkipe().add(dogodki.najdiEkipo(n.teamId())));
			uporabniki.save(u);
		}
	}
}
