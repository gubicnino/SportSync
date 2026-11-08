package si.um.feri.sportsync.llm;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import si.um.feri.sportsync.llm.LlmTestniPodatki.LazenLlm;
import si.um.feri.sportsync.llm.LlmTestniPodatki.LazniPodatki;

class F1SporedControllerTest {

	private static final String TELO = """
			{"ekipaId": "ferrari", "datum": "2026-11-15", "okno": 7, "casovniPas": "Europe/Ljubljana",
			 "seje": ["DIRKA", "KVALIFIKACIJE"], "opomba": ""}
			""";

	private static MockMvc mvc(LazniPodatki podatki, LlmOdjemalec llm) {
		F1SporedService storitev = new F1SporedService(podatki, llm, LlmTestniPodatki.URA);
		return MockMvcBuilders.standaloneSetup(new F1SporedController(storitev)).build();
	}

	@Test
	void spored_vrneDogodkeSKomentarji() throws Exception {
		mvc(new LazniPodatki(), new LazenLlm(LlmTestniPodatki.VELJAVEN_ODGOVOR))
				.perform(post("/api/llm/f1/spored").contentType(MediaType.APPLICATION_JSON).content(TELO))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ekipa").value("Ferrari"))
				.andExpect(jsonPath("$.odDatuma").value("2026-11-08"))
				.andExpect(jsonPath("$.dogodki.length()").value(3))
				.andExpect(jsonPath("$.dogodki[0].status").value("KONCANO"))
				.andExpect(jsonPath("$.dogodki[0].pomembnost").value(4))
				.andExpect(jsonPath("$.model").value("testni/model:free"))
				.andExpect(jsonPath("$.prompt", containsString("Ferrari")));
	}

	@Test
	void ekipe_zaDropdown() throws Exception {
		mvc(new LazniPodatki(), new LazenLlm())
				.perform(get("/api/llm/f1/ekipe").param("sezona", "2026"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value("ferrari"))
				.andExpect(jsonPath("$[0].ime").value("Ferrari"));
	}

	@Test
	void neveljavenVnos_vrne400() throws Exception {
		MockMvc mvc = mvc(new LazniPodatki(), new LazenLlm());

		mvc.perform(post("/api/llm/f1/spored").contentType(MediaType.APPLICATION_JSON)
				.content(TELO.replace("\"okno\": 7", "\"okno\": 30")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.napaka", containsString("Okno")));
		mvc.perform(post("/api/llm/f1/spored").contentType(MediaType.APPLICATION_JSON)
				.content(TELO.replace("2026-11-15", "15. 11. 2026")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.napaka", containsString("datuma")));
		mvc.perform(get("/api/llm/f1/ekipe").param("sezona", "abc"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void jolpicaNedosegljiva_vrne502() throws Exception {
		LazniPodatki podatki = new LazniPodatki();
		podatki.napaka = true;

		mvc(podatki, new LazenLlm())
				.perform(post("/api/llm/f1/spored").contentType(MediaType.APPLICATION_JSON).content(TELO))
				.andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.napaka", containsString("Jolpica")));
	}

	@Test
	void brezApiKljuca_vrne503() throws Exception {
		LlmOdjemalec brezKljuca = (s, u) -> {
			throw new LlmNiNastavljenException();
		};

		mvc(new LazniPodatki(), brezKljuca)
				.perform(post("/api/llm/f1/spored").contentType(MediaType.APPLICATION_JSON).content(TELO))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.napaka", containsString("OPENROUTER_API_KEY")));
	}
}
