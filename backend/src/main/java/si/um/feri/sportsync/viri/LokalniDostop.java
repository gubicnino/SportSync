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
 * Aplikacija nima prijave, zato tuja spletna stran v istem brskalniku ne sme spreminjati podatkov
 * (CSRF) ali jih brati prek preusmerjene domene (DNS rebinding).
 */
@Component
@Profile("web")
public class LokalniDostop extends OncePerRequestFilter {

	private static final Set<String> GOSTITELJI = Set.of("localhost", "127.0.0.1");

	@Override
	protected void doFilterInternal(HttpServletRequest zahtevek, HttpServletResponse odgovor, FilterChain veriga)
			throws ServletException, IOException {
		boolean sprememba = !Set.of("GET", "HEAD").contains(zahtevek.getMethod());
		if (!GOSTITELJI.contains(zahtevek.getServerName())
				|| sprememba && "cross-site".equals(zahtevek.getHeader("Sec-Fetch-Site"))) {
			odgovor.sendError(HttpServletResponse.SC_FORBIDDEN);
			return;
		}
		veriga.doFilter(zahtevek, odgovor);
	}
}
