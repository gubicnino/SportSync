package si.um.feri.sportsync.opendata;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SportActivityControllerTest {

	private MockMvc mvc;

	@BeforeEach
	void pripravi() throws IOException {
		PxFile px = PxParser.parse(Files.readAllBytes(Path.of("data/0887601S.PX")));
		SportActivityService storitev = new SportActivityService(SportActivityPodatki.izPx(px, "test"));
		mvc = MockMvcBuilders.standaloneSetup(new SportActivityController(storitev)).build();
	}

	@Test
	void brezFiltrov_vrnePorazdelitev() throws Exception {
		mvc.perform(get("/api/opendata/sport-activity"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.podatki.length()").value(6))
				.andExpect(jsonPath("$.podatki[5].pogostost").value("Nikoli"))
				.andExpect(jsonPath("$.podatki[5].delez").value(13.0))
				.andExpect(jsonPath("$.filtri.spol[1].koda").value("1"));
	}

	@Test
	void primerjavaLeti_vrneRazlike() throws Exception {
		mvc.perform(get("/api/opendata/sport-activity").param("primerjava", "leti").param("spol", "2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.letoOd").value("2022"))
				.andExpect(jsonPath("$.podatki[0].razlika").exists());
	}

	@Test
	void poStarosti_vrneSestSkupin() throws Exception {
		mvc.perform(get("/api/opendata/sport-activity/po-starosti").param("leto", "2022"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.podatki.length()").value(6));
	}

	@Test
	void neveljavenFilter_vrne400() throws Exception {
		mvc.perform(get("/api/opendata/sport-activity").param("starost", "99"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.napaka", containsString("starost")));
		mvc.perform(get("/api/opendata/sport-activity").param("primerjava", "spol"))
				.andExpect(status().isBadRequest());
	}
}
