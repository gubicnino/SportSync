package si.um.feri.sportsync.viri;

import java.io.IOException;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;

import si.um.feri.sportsync.xmljson.model.Sport;

/** Prebere novice iz BBC Sport RSS (XML), po en kanal na sport. */
public class NoviceOdjemalec {

	public record Novica(Sport sport, String naslov, String opis, String url, String slikaUrl, Instant objavljeno) {
	}

	private static final Map<Sport, String> KANALI = Map.of(
			Sport.FOOTBALL, "football", Sport.F1, "formula1", Sport.BASKETBALL, "basketball");
	private static final int NAJVEC_NA_SPORT = 20;

	public List<Novica> novice() throws IOException {
		List<Novica> vse = new ArrayList<>();
		for (var kanal : KANALI.entrySet()) {
			Document xml = Jsoup.connect(Vir.BBC.url() + "/" + kanal.getValue() + "/rss.xml")
					.timeout(15_000).parser(Parser.xmlParser()).ignoreContentType(true).get();
			vse.addAll(razcleni(xml, kanal.getKey()));
		}
		vse.sort(Comparator.comparing(Novica::objavljeno).reversed());
		return vse;
	}

	static List<Novica> razcleni(Document xml, Sport sport) {
		return xml.select("channel > item").stream().limit(NAJVEC_NA_SPORT).map(i -> {
			Element slika = i.selectFirst("media|thumbnail");
			return new Novica(sport, besedilo(i, "title"), besedilo(i, "description"), besedilo(i, "link"),
					slika == null ? null : slika.attr("url"),
					ZonedDateTime.parse(besedilo(i, "pubDate"), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant());
		}).toList();
	}

	private static String besedilo(Element clen, String oznaka) {
		Element e = clen.selectFirst("> " + oznaka);
		return e == null ? "" : e.text();
	}
}
