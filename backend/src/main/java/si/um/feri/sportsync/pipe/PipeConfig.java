package si.um.feri.sportsync.pipe;

import java.nio.file.Path;
import java.time.Duration;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import si.um.feri.sportsync.sport.SkupniPodatki;

/**
 * Naloga 7 (poimenovane cevi): odjemalec cevi do C# streznika {@code pipe-server} in storitev, ki
 * mu posilja tekme. Vklopi se s profilom {@code pipe} (glej {@code application-pipe.properties}).
 * Streznik je loceni proces; aplikacija se zazene tudi, ce ta se ne tece.
 */
@Configuration
@ConditionalOnProperty(name = "pipe.enabled", havingValue = "true")
public class PipeConfig {

	@Bean
	PipeOdjemalec pipeOdjemalec(
			@Value("${pipe.name:sportsync-stats}") String ime,
			@Value("${pipe.timeout-ms:3000}") long rokMs,
			@Value("${pipe.retries:4}") int poskusov,
			@Value("${pipe.retry-delay-ms:150}") long zamikMs) {
		return new PipeOdjemalec(Povezava.zaCev(ime), Duration.ofMillis(rokMs), poskusov, Duration.ofMillis(zamikMs));
	}

	@Bean
	StatistikaService statistikaService(
			PipeOdjemalec pipeOdjemalec,
			@Value("${pipe.name:sportsync-stats}") String ime,
			@Value("${xmljson.data-dir:data}") String mapaPodatkov,
			@Value("${pipe.extra-matches:rezultati-sezona.xml}") String dodatneTekme,
			ObjectProvider<SkupniPodatki> baza) {
		SkupniPodatki izBaze = baza.getIfAvailable();
		if (izBaze != null) {
			return new StatistikaService(pipeOdjemalec, Povezava.opisCevi(ime), izBaze::uradni);
		}
		return new StatistikaService(pipeOdjemalec, Povezava.opisCevi(ime), Path.of(mapaPodatkov), dodatneTekme);
	}
}
