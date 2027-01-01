package si.um.feri.sportsync.sport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import io.grpc.ManagedChannel;
import si.um.feri.sportsync.grpc.proto.DogodkiZahtevek;
import si.um.feri.sportsync.grpc.proto.SportSyncStoritevGrpc;
import si.um.feri.sportsync.obvestila.ObvestiloRepozitorij;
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
	@Autowired ManagedChannel grpcKanal;
	@Autowired WebApplicationContext kontekst;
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

	// ---------------------------------------------------------------- prijava

	private MvcResult klic(MockHttpServletRequestBuilder zahtevek, MockHttpSession seja, String telo, int status) throws Exception {
		if (seja != null) {
			zahtevek.session(seja);
		}
		if (telo != null) {
			zahtevek.contentType(MediaType.APPLICATION_JSON).content(telo);
		}
		return MockMvcBuilders.webAppContextSetup(kontekst).build().perform(zahtevek).andExpect(status().is(status)).andReturn();
	}

	private MockHttpSession registriraj(String ime) throws Exception {
		return (MockHttpSession) klic(post("/api/racun"), null, prijava(ime, "skrivnost1"), 201).getRequest().getSession();
	}

	private static String prijava(String ime, String geslo) {
		return "{\"ime\":\"" + ime + "\",\"geslo\":\"" + geslo + "\"}";
	}

	@Test
	void brezPrijaveNiDostopa() throws Exception {
		klic(get("/api/racun"), null, null, 204);
		for (String pot : List.of("/api/racun/dogodki", "/api/grpc/dogodki", "/api/grpc/pretok", "/api/dogodki/izvoz",
				"/api/obvestila", "/api/novice", "/api/tok")) {
			klic(get(pot), null, null, 401);
		}
		klic(put("/api/racun/izbira"), null, "{\"sporti\":[\"F1\"]}", 401);
		klic(delete("/api/racun"), null, null, 401);
	}

	@Test
	void registracijaPrijavaInOdjava() throws Exception {
		MvcResult r = klic(post("/api/racun"), null, prijava("Eva", "skrivnost1"), 201);
		assertThat(r.getResponse().getContentAsString()).contains("Eva").doesNotContain("geslo", "$2a$");
		assertThat(uporabniki.findFirstByImeIgnoreCase("EVA").orElseThrow().getGeslo()).startsWith("$2a$");
		klic(post("/api/racun"), null, prijava("eva", "drugo-geslo"), 400);
		klic(post("/api/racun"), null, prijava("Jan", "kratko"), 400);
		klic(post("/api/racun"), null, prijava("Jan", "a".repeat(73)), 400);

		klic(post("/api/racun/prijava"), null, prijava("Eva", "napacno-geslo"), 401);
		klic(post("/api/racun/prijava"), null, prijava("Neznan", "skrivnost1"), 401);
		MockHttpSession seja = (MockHttpSession) klic(post("/api/racun/prijava"), null, prijava("eva", "skrivnost1"), 200)
				.getRequest().getSession();
		klic(get("/api/racun"), seja, null, 200);
		klic(post("/api/racun/odjava"), seja, null, 204);
		assertThat(seja.isInvalid()).isTrue();
	}

	@Test
	void odjavaZapreTokObvestil() throws Exception {
		MockHttpSession seja = registriraj("Eva");
		var tok = klic(get("/api/tok"), seja, null, 200);
		assertThatThrownBy(() -> tok.getAsyncResult(100)).isInstanceOf(IllegalStateException.class); // se odprt
		klic(post("/api/racun/odjava"), seja, null, 204);
		tok.getAsyncResult(1000); // zakljucen, sicer vrze napako
	}

	@Test
	void grpcBrezKljucaZavrne() {
		var odjemalec = SportSyncStoritevGrpc.newBlockingStub(grpcKanal);
		assertThatThrownBy(() -> odjemalec.isciDogodke(DogodkiZahtevek.getDefaultInstance()))
				.hasMessageContaining("UNAUTHENTICATED");
	}

	@Test
	void racunBrezGeslaPrevzameRegistracija() throws Exception {
		UporabnikEntiteta star = new UporabnikEntiteta();
		star.setIme("Nino");
		star.setSporti(Set.of(Sport.F1));
		star = uporabniki.save(star);
		klic(post("/api/racun/prijava"), null, prijava("Nino", ""), 401);
		registriraj("Nino");
		assertThat(uporabniki.findByZeton(star.getZeton())).isEmpty();
		assertThat(uporabniki.findAll()).singleElement().extracting(UporabnikEntiteta::getId).isEqualTo(star.getId());
	}

	@Test
	void vsakVidiSamoSvojUrnik() throws Exception {
		storitev.zdruzi(List.of(arsenal, chelsea), List.of(tekma(EventStatus.SCHEDULED, null, null)));
		MockHttpSession eva = registriraj("Eva");
		MockHttpSession jan = registriraj("Jan");
		klic(put("/api/racun/izbira"), eva, "{\"sporti\":[]}", 400);
		klic(put("/api/racun/izbira"), eva, "{\"sporti\":[\"F1\",\"FOOTBALL\"],\"ekipe\":[\"espn-fb:1\",\"neznana\"]}", 200);
		klic(put("/api/racun/izbira"), jan, "{\"sporti\":[\"F1\"]}", 200);
		UporabnikEntiteta u = uporabniki.findFirstByImeIgnoreCase("Eva").orElseThrow();
		assertThat(u.getCeliSporti()).containsExactly(Sport.F1);
		assertThat(u.getEkipe()).containsExactly(arsenal.id());

		String dogodek = "{\"sport\":\"F1\",\"naslov\":\"Ogled pri Evi\",\"datum\":\"" + LocalDate.now(ZoneOffset.UTC) + "\"}";
		klic(post("/api/dogodki"), eva, dogodek, 201);
		String id = dogodki.findByIdStartingWith(DogodkiService.predpona(u.getId())).get(0).getId();
		for (String pot : List.of("/api/grpc/dogodki", "/api/racun/dogodki", "/api/dogodki/izvoz")) {
			assertThat(klic(get(pot), eva, null, 200).getResponse().getContentAsString()).contains("espn:1", "Ogled pri Evi");
			assertThat(klic(get(pot), jan, null, 200).getResponse().getContentAsString()).doesNotContain("espn:1", "Ogled pri Evi");
		}
		klic(get("/api/grpc/dogodki/" + id), jan, null, 404);
		klic(put("/api/dogodki/" + id), jan, dogodek, 404);
		klic(delete("/api/dogodki/" + id), jan, null, 404);

		klic(delete("/api/racun"), eva, null, 204);
		assertThat(dogodki.existsById(id)).isFalse();
		assertThat(uporabniki.findAll()).extracting(UporabnikEntiteta::getIme).containsExactly("Jan");
	}

	@Test
	void urejatiSeDajoSamoRocniDogodki() {
		storitev.zdruzi(List.of(arsenal, chelsea), List.of(tekma(EventStatus.SCHEDULED, null, null)));
		assertThatThrownBy(() -> storitev.izbrisi(1, "espn:1")).isInstanceOf(IllegalArgumentException.class);

		String id = storitev.dodaj(1, tekma(EventStatus.FINISHED, 9, 0)).id();
		assertThat(podatki.vsi().dogodki()).hasSize(2);
		assertThat(podatki.uradni().dogodki()).extracting(d -> d.id()).containsExactly("espn:1");
		storitev.izbrisi(1, id);
		assertThat(podatki.vsi().dogodki()).hasSize(1);
	}

	@Test
	void uvozXmlPoveziEkipePoImenu() throws Exception {
		Ekipa bayern = new Ekipa("espn-fb:3", Sport.FOOTBALL, "Bayern Munich", "MUN", "Bundesliga", null, null, null);
		storitev.zdruzi(List.of(arsenal, chelsea, bayern), List.of());
		assertThat(storitev.najdiEkipo("fd:5")).isEqualTo(bayern.id());
		byte[] xml = Files.readAllBytes(Path.of("data/dogodki.xml"));
		int uvozenih = storitev.uvozi(1, xml);
		assertThat(storitev.uvozi(1, xml)).isEqualTo(uvozenih);
		assertThat(dogodki.count()).isEqualTo(uvozenih);
		assertThat(dogodki.findById("rocno:1:fd:537812").orElseThrow().getDomaciId()).isEqualTo(arsenal.id());
	}
}
