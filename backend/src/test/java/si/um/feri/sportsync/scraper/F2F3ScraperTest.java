package si.um.feri.sportsync.scraper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

class F2F3ScraperTest {

	@Test
	void prebereMestoImeInVsotoTock() {
		var doc = Jsoup.parse("""
				<table><tbody>
				<tr><th><span>1</span><span>A. Dunne</span></th><td>6</td><td>18</td><th>242</th></tr>
				<tr><th><span>2</span><span><span><img src="logo.webp" alt=""/></span><span>Campos Racing</span></span></th><td>8</td><th>190</th></tr>
				</tbody></table>""");

		assertThat(F2F3Scraper.razcleni(doc)).containsExactly(
				new F2F3Scraper.Uvrstitev(1, "A. Dunne", 242, null),
				new F2F3Scraper.Uvrstitev(2, "Campos Racing", 190, "logo.webp"));
	}

	@Test
	void spremenjenaStranJeNapaka() {
		assertThatThrownBy(() -> F2F3Scraper.razcleni(Jsoup.parse("<p>x</p>"))).isInstanceOf(IllegalStateException.class);
	}
}
