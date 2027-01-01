package si.um.feri.sportsync.sport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import si.um.feri.sportsync.obvestila.ObvestiloRepozitorij;
import si.um.feri.sportsync.uporabnik.UporabnikController;
import si.um.feri.sportsync.uporabnik.UporabnikEntiteta;
import si.um.feri.sportsync.uporabnik.UporabnikRepozitorij;
import si.um.feri.sportsync.viri.OsvezevanjeService;
import si.um.feri.sportsync.xmljson.model.Dogodek;
import si.um.feri.sportsync.xmljson.model.Ekipa;
import si.um.feri.sportsync.xmljson.model.EventStatus;
import si.um.feri.sportsync.xmljson.model.EventType;
import si.um.feri.sportsync.xmljson.model.Sport;

/** Profil "web" z bazo v spominu in brez klicev zunanjih virov. */
@SpringBootTest(properties = { "spring.datasource.url=jdbc:h2:mem:test", "grpc.port=0", "opendata.px-url=" })
@ActiveProfiles("web")
class WebAplikacijaTest {

	@Autowired DogodkiService storitev;
	@Autowired SkupniPodatki podatki;
	@Autowired DogodekRepozitorij dogodki;
	@Autowired EkipaRepozitorij ekipe;
	@Autowired UporabnikRepozitorij uporabniki;
	@Autowired UporabnikController uporabnikController;
	@Autowired ObvestiloRepozitorij obvestila;
	@MockitoBean OsvezevanjeService osvezevanje;

	private final Ekipa arsenal = new Ekipa("espn-fb:1", Sport.FOOTBALL, "Arsenal", "ARS", "Premier League", null, null, null);
	private final Ekipa chelsea = new Ekipa("espn-fb:2", Sport.FOOTBALL, "Chelsea", "CHE", "Premier League", null, null, null);

	@BeforeEach
	void pocisti() {
		dogodki.deleteAll();
		ekipe.deleteAll();
		uporabniki.deleteAll();
		obvestila.deleteAll();
	}

	private Dogodek tekma(EventStatus status, Integer domaci, Integer gostje) {
		return new Dogodek("espn:1", Sport.FOOTBALL, EventType.MATCH, "Premier League", null,
				LocalDate.now(ZoneOffset.UTC), LocalTime.NOON, "Emirates", status, arsenal.id(), chelsea.id(), domaci, gostje, null);
	}

	@Test
	void konecTekmePrekVodilaObvestiSamoNarocnika() throws InterruptedException {
		UporabnikEntiteta ana = new UporabnikEntiteta();
		ana.setIme("Ana");
		ana.setEkipe(Set.of(arsenal.id()));
		ana = uporabniki.save(ana);
		UporabnikEntiteta maja = new UporabnikEntiteta();
		maja.setIme("Maja");
		maja.setCeliSporti(Set.of(Sport.F1));
		maja = uporabniki.save(maja);

		assertThat(storitev.zdruzi(List.of(arsenal, chelsea), List.of(tekma(EventStatus.SCHEDULED, null, null)))).isEqualTo(1);
		assertThat(storitev.zdruzi(List.of(arsenal, chelsea), List.of(tekma(EventStatus.SCHEDULED, null, null)))).isZero();
		storitev.zdruzi(List.of(arsenal, chelsea), List.of(tekma(EventStatus.FINISHED, 2, 1)));

		long rok = System.nanoTime() + Duration.ofSeconds(5).toNanos();
		while (obvestila.count() == 0 && System.nanoTime() < rok) {
			Thread.sleep(20);
		}
		assertThat(obvestila.findByUporabnikIdOrderByIdDesc(ana.getId())).singleElement()
				.satisfies(o -> assertThat(o.getBesedilo()).contains("Arsenal vs Chelsea", "2 : 1"));
		assertThat(obvestila.findByUporabnikIdOrderByIdDesc(maja.getId())).isEmpty();
	}

	@Test
	void sportBrezEkipeSeSpremljaVCeloti() {
		storitev.zdruzi(List.of(arsenal, chelsea), List.of());
		var u = uporabnikController.dodaj(new UporabnikController.Vnos("Eva", Set.of(Sport.F1, Sport.FOOTBALL),
				Set.of(arsenal.id(), "neznana")));
		assertThat(u.getCeliSporti()).containsExactly(Sport.F1);
		assertThat(u.getEkipe()).containsExactly(arsenal.id());

		u = uporabnikController.uredi(u.getId(), new UporabnikController.Vnos("Eva", Set.of(Sport.BASKETBALL), Set.of(arsenal.id())));
		assertThat(u.getCeliSporti()).containsExactly(Sport.BASKETBALL);
		assertThat(u.getEkipe()).isEmpty();
		assertThatThrownBy(() -> uporabnikController.dodaj(new UporabnikController.Vnos("Jan", Set.of(), Set.of())))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void urejatiSeDajoSamoRocniDogodki() {
		storitev.zdruzi(List.of(arsenal, chelsea), List.of(tekma(EventStatus.SCHEDULED, null, null)));
		assertThatThrownBy(() -> storitev.izbrisi("espn:1")).isInstanceOf(IllegalArgumentException.class);

		String id = storitev.dodaj(tekma(EventStatus.FINISHED, 9, 0)).id();
		assertThat(podatki.vsi().dogodki()).hasSize(2);
		assertThat(podatki.uradni().dogodki()).extracting(d -> d.id()).containsExactly("espn:1");
		storitev.izbrisi(id);
		assertThat(podatki.vsi().dogodki()).hasSize(1);
	}

	@Test
	void uvozXmlPoveziEkipePoImenu() throws Exception {
		Ekipa bayern = new Ekipa("espn-fb:3", Sport.FOOTBALL, "Bayern Munich", "MUN", "Bundesliga", null, null, null);
		storitev.zdruzi(List.of(arsenal, chelsea, bayern), List.of());
		assertThat(storitev.najdiEkipo("fd:5")).isEqualTo(bayern.id());
		byte[] xml = Files.readAllBytes(Path.of("data/dogodki.xml"));
		int uvozenih = storitev.uvozi(xml);
		assertThat(storitev.uvozi(xml)).isEqualTo(uvozenih);
		assertThat(dogodki.count()).isEqualTo(uvozenih);
		assertThat(dogodki.findById("rocno:fd:537812").orElseThrow().getDomaciId()).isEqualTo(arsenal.id());
	}
}
