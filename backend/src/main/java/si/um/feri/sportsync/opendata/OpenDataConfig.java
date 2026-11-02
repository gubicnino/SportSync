package si.um.feri.sportsync.opendata;

import java.nio.file.Path;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Naloga 3 (Odprti podatki): tabelo nalozi enkrat ob zagonu in jo hrani v spominu. Vklopi se s
 * profilom {@code opendata} (glej {@code application-opendata.properties}).
 */
@Configuration
@ConditionalOnProperty(name = "opendata.enabled", havingValue = "true")
public class OpenDataConfig {

	@Bean
	SportActivityService sportActivityService(
			@Value("${opendata.px-url:}") String url,
			@Value("${opendata.px-file:data/0887601S.PX}") String datoteka,
			@Value("${opendata.timeout-ms:10000}") long casovnaOmejitevMs) {
		PxLoader nalagalnik = new PxLoader(url, Path.of(datoteka), Duration.ofMillis(casovnaOmejitevMs));
		return new SportActivityService(nalagalnik.nalozi());
	}
}
