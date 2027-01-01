package si.um.feri.sportsync.sport;

import java.util.List;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import si.um.feri.sportsync.xmljson.DataLinker;
import si.um.feri.sportsync.xmljson.XmlLoader.XmlPodatki;
import si.um.feri.sportsync.xmljson.model.Dogodek;
import si.um.feri.sportsync.xmljson.povezava.PovezaniPodatki;

/**
 * Trenutno stanje baze v obliki, ki jo poznajo moduli iz nalog 1, 5 in 7 (gRPC, poimenovane cevi,
 * izvoz). Nadomesti izmisljene podatke iz {@code data/*.xml}.
 */
@Component
@Profile("web")
public class SkupniPodatki {

	private final EkipaRepozitorij ekipe;
	private final DogodekRepozitorij dogodki;

	public SkupniPodatki(EkipaRepozitorij ekipe, DogodekRepozitorij dogodki) {
		this.ekipe = ekipe;
		this.dogodki = dogodki;
	}

	public PovezaniPodatki vsi() {
		return povezi(dogodki.findAll().stream().map(DogodekEntiteta::zapis).toList());
	}

	/** Brez rocno dodanih dogodkov, da ti ne spreminjajo lestvic in statistike. */
	public PovezaniPodatki uradni() {
		return povezi(dogodki.findAll().stream().map(DogodekEntiteta::zapis)
				.filter(d -> !DogodkiService.jeRocni(d.id())).toList());
	}

	private PovezaniPodatki povezi(List<Dogodek> zapisi) {
		var vseEkipe = ekipe.findAll().stream().map(EkipaEntiteta::zapis).toList();
		return new DataLinker().povezi(new XmlPodatki(vseEkipe, zapisi, List.of()));
	}
}
