package si.um.feri.sportsync.viri;

import java.util.Map;
import java.util.NoSuchElementException;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Naloga 6: razporejanje (osvezevanje virov), asinhroni poslusalci event busa in enotna oblika napak. */
@Configuration
@Profile("web")
@EnableScheduling
@EnableAsync
public class WebConfig {

	@RestControllerAdvice
	@Profile("web")
	static class Napake {

		@ExceptionHandler(NoSuchElementException.class)
		@ResponseStatus(HttpStatus.NOT_FOUND)
		Map<String, String> niNajdeno(NoSuchElementException e) {
			return Map.of("napaka", e.getMessage());
		}

		@ExceptionHandler(IllegalArgumentException.class)
		@ResponseStatus(HttpStatus.BAD_REQUEST)
		Map<String, String> neveljavno(IllegalArgumentException e) {
			return Map.of("napaka", e.getMessage());
		}

		@ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class })
		@ResponseStatus(HttpStatus.BAD_REQUEST)
		Map<String, String> neberljivo(Exception e) {
			return Map.of("napaka", "Zahtevek ni veljaven (preverite obliko datuma in izbrane vrednosti).");
		}
	}
}
