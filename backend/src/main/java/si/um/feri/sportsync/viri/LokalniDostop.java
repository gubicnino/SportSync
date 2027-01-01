package si.um.feri.sportsync.viri;

import java.io.IOException;
import java.util.Set;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tuja spletna stran v istem brskalniku ne sme s piskotkom prijavljenega uporabnika spreminjati
 * podatkov (CSRF) ali jih brati prek preusmerjene domene (DNS rebinding).
 */
@Component
@Profile("web")
public class LokalniDostop extends OncePerRequestFilter {

	private static final Set<String> GOSTITELJI = Set.of("localhost", "127.0.0.1");
	private static final Set<String> DOVOLJEN_IZVOR = Set.of("same-origin", "none");

	@Override
	protected void doFilterInternal(HttpServletRequest zahtevek, HttpServletResponse odgovor, FilterChain veriga)
			throws ServletException, IOException {
		String izvor = zahtevek.getHeader("Sec-Fetch-Site"); // programi, ki niso brskalnik, je nimajo
		boolean sprememba = !Set.of("GET", "HEAD").contains(zahtevek.getMethod());
		if (!GOSTITELJI.contains(zahtevek.getServerName())
				|| sprememba && !DOVOLJEN_IZVOR.contains(izvor == null ? "none" : izvor)) {
			odgovor.sendError(HttpServletResponse.SC_FORBIDDEN);
			return;
		}
		veriga.doFilter(zahtevek, odgovor);
	}
}
