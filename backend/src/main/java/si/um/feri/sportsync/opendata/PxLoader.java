package si.um.feri.sportsync.opendata;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Nalozi tabelo: najprej poskusi zivo s streznika SURS, ob kakrsnikoli napaki (omrezje, HTTP
 * status, pokvarjena datoteka) pa uporabi lokalno kopijo v {@code data/}.
 */
public class PxLoader {

	private static final Logger log = LoggerFactory.getLogger(PxLoader.class);

	private final String url;
	private final Path lokalnaDatoteka;
	private final Duration casovnaOmejitev;

	public PxLoader(String url, Path lokalnaDatoteka, Duration casovnaOmejitev) {
		this.url = url;
		this.lokalnaDatoteka = lokalnaDatoteka;
		this.casovnaOmejitev = casovnaOmejitev;
	}

	public SportActivityPodatki nalozi() {
		if (url != null && !url.isBlank()) {
			try {
				SportActivityPodatki podatki = SportActivityPodatki.izPx(PxParser.parse(prenesi()), "živo s " + url);
				log.info("Tabela 0887601S nalozena s {}", url);
				return podatki;
			} catch (IOException | IllegalArgumentException e) {
				log.warn("Zivega prenosa s {} ni bilo mogoce uporabiti ({}), uporabljam {}",
						url, e.getMessage(), lokalnaDatoteka);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				log.warn("Prenos s {} prekinjen, uporabljam {}", url, lokalnaDatoteka);
			}
		}
		try {
			byte[] vsebina = Files.readAllBytes(lokalnaDatoteka);
			log.info("Tabela 0887601S nalozena iz {}", lokalnaDatoteka.toAbsolutePath().normalize());
			return SportActivityPodatki.izPx(PxParser.parse(vsebina), "lokalna kopija " + lokalnaDatoteka);
		} catch (IOException e) {
			throw new UncheckedIOException("Tabele ni mogoce prebrati iz " + lokalnaDatoteka, e);
		}
	}

	private byte[] prenesi() throws IOException, InterruptedException {
		HttpClient odjemalec = HttpClient.newBuilder()
				.connectTimeout(casovnaOmejitev)
				.followRedirects(HttpClient.Redirect.NORMAL)
				.build();
		HttpRequest zahtevek = HttpRequest.newBuilder(URI.create(url)).timeout(casovnaOmejitev).GET().build();
		HttpResponse<byte[]> odgovor = odjemalec.send(zahtevek, HttpResponse.BodyHandlers.ofByteArray());
		if (odgovor.statusCode() != 200) {
			throw new IOException("HTTP " + odgovor.statusCode());
		}
		return odgovor.body();
	}
}
