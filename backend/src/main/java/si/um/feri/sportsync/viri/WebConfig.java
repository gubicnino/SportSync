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
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import si.um.feri.sportsync.uporabnik.Seja;

/** Naloga 6: razporejanje (osvezevanje virov), asinhroni poslusalci event busa, obvezna prijava in enotna oblika napak. */
@Configuration
@Profile("web")
@EnableScheduling
@EnableAsync
public class WebConfig implements WebMvcConfigurer {

	private final Seja seja;

	public WebConfig(Seja seja) {
		this.seja = seja;
	}

	/** Brez prijave so dostopni samo registracija, prijava, odjava in stanje prijave. */
	@Override
	public void addInterceptors(InterceptorRegistry registri) {
		registri.addInterceptor(seja).addPathPatterns("/api/**")
				.excludePathPatterns("/api/racun", "/api/racun/prijava", "/api/racun/odjava");
	}

	@RestControllerAdvice
	@Profile("web")
	static class Napake {

		@ExceptionHandler(NoSuchElementException.class)
		@ResponseStatus(HttpStatus.NOT_FOUND)
		Map<String, String> niNajdeno(NoSuchElementException e) {
			return Map.of("napaka", e.getMessage());
		}

		@ExceptionHandler(Seja.NiPrijave.class)
		@ResponseStatus(HttpStatus.UNAUTHORIZED)
		Map<String, String> niPrijave(Seja.NiPrijave e) {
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
