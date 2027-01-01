package si.um.feri.sportsync.scraper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

/** Prebere lestvici voznikov in mostev Formule 2 in 3 z uradnih strani (HTML tabela). */
public class F2F3Scraper {

	public record Uvrstitev(int mesto, String ime, int tocke, String logoUrl) {
	}

	public record Lestvici(String sezona, List<Uvrstitev> vozniki, List<Uvrstitev> mostva) {
	}

	private static final Pattern SEZONA = Pattern.compile("/standings/(\\d{4})/");

	/** @param formula 2 ali 3 */
	public Lestvici lestvici(int formula) throws IOException {
		String osnova = "https://www.fiaformula" + formula + ".com/Standings/";
		Document vozniki = prenesi(osnova + "Driver");
		// stran preusmeri na zadnjo sezono, npr. /en/standings/2026/drivers
		Matcher m = SEZONA.matcher(vozniki.location());
		return new Lestvici(m.find() ? m.group(1) : "", razcleni(vozniki), razcleni(prenesi(osnova + "Team")));
	}

	private static Document prenesi(String url) throws IOException {
		return Jsoup.connect(url).timeout(20_000).maxBodySize(0).get();
	}

	/** Vrstica: {@code <th>} z mestom in imenom, {@code <td>} po dirkah, zadnji {@code <th>} je vsota tock. */
	static List<Uvrstitev> razcleni(Document doc) {
		List<Uvrstitev> lestvica = new ArrayList<>();
		for (Element vrstica : doc.select("table tbody tr")) {
			Elements glave = vrstica.select("> th");
			if (glave.size() < 2) {
				continue;
			}
			Elements deli = glave.first().select("> span");
			String tocke = glave.last().text().trim();
			if (deli.size() < 2 || !deli.first().text().matches("\\d+") || !tocke.matches("\\d+")) {
				continue;
			}
			Element logo = glave.first().selectFirst("img");
			lestvica.add(new Uvrstitev(Integer.parseInt(deli.first().text()), deli.get(1).text(),
					Integer.parseInt(tocke), logo == null ? null : logo.attr("src")));
		}
		if (lestvica.isEmpty()) {
			throw new IllegalStateException("Na strani " + doc.location() + " ni lestvice (spremenjen HTML?).");
		}
		return lestvica;
	}
}
