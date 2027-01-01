package si.um.feri.sportsync.llm;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Odjemalec za Jolpica-F1 (naslednik Ergast API, brez kljuca, 4 zahtevki/s). {@code ekipaId} mora
 * biti ze preverjen ({@code [a-z0-9_]+}), ker se vstavi v pot URL-ja.
 */
public class JolpicaClient implements F1Podatki {

	private static final int NAJVEC_ZAPISOV = 100;

	private final String osnovniUrl;
	private final Duration casovnaOmejitev;
	private final HttpClient http;

	public JolpicaClient(String osnovniUrl, Duration casovnaOmejitev) {
		this.osnovniUrl = osnovniUrl.endsWith("/") ? osnovniUrl.substring(0, osnovniUrl.length() - 1) : osnovniUrl;
		this.casovnaOmejitev = casovnaOmejitev;
		this.http = HttpClient.newBuilder()
				.connectTimeout(casovnaOmejitev)
				.followRedirects(HttpClient.Redirect.NORMAL)
				.build();
	}

	@Override
	public List<Ekipa> ekipe(int sezona) {
		return JolpicaParser.ekipe(pridobi("/" + sezona + "/constructors/"));
	}

	@Override
	public List<Seja> koledar(int sezona) {
		return JolpicaParser.koledar(pridobi("/" + sezona + "/races/"));
	}

	@Override
	public List<RezultatDirke> rezultati(int sezona, String ekipaId) {
		return JolpicaParser.rezultati(pridobi("/" + sezona + "/constructors/" + ekipaId + "/results/"));
	}

	@Override
	public List<String> dirkaci(int sezona, String ekipaId) {
		return JolpicaParser.dirkaci(pridobi("/" + sezona + "/constructors/" + ekipaId + "/drivers/"));
	}

	@Override
	public Map<Integer, String> zmagovalci(int sezona) {
		return JolpicaParser.zmagovalci(pridobi("/" + sezona + "/results/1/"));
	}

	private String pridobi(String pot) {
		URI uri = URI.create(osnovniUrl + pot + "?limit=" + NAJVEC_ZAPISOV);
		HttpRequest zahtevek = HttpRequest.newBuilder(uri)
				.timeout(casovnaOmejitev)
				.header("Accept", "application/json")
				.GET()
				.build();
		try {
			HttpResponse<String> odgovor = http.send(zahtevek, HttpResponse.BodyHandlers.ofString());
			if (odgovor.statusCode() != 200) {
				throw new ZunanjaStoritevException("Jolpica-F1 je vrnila HTTP " + odgovor.statusCode() + " za " + pot);
			}
			return odgovor.body();
		} catch (IOException e) {
			throw new ZunanjaStoritevException("Jolpica-F1 ni dosegljiva: " + e.getMessage(), e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new ZunanjaStoritevException("Zahtevek na Jolpica-F1 je bil prekinjen.", e);
		}
	}
}
