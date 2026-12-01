package com.str.backend.auth.access;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Prekida sesiju koja po ograničenom pristupu više ne smije postojati: nastala je prije
 * uključivanja ograničenja ili prije nego što je OIB maknut s popisa. Sesije su u JDBC tablici
 * pa prežive restart, a provjera pri prijavi ({@code NiasSamlConfig}) ih ne vidi.
 *
 * <p>Stoji ispred {@code AnonymousAuthenticationFilter}: nakon brisanja konteksta zahtjev
 * nastavlja kao anoniman, pa zaštićeni endpoint vraća 401 (a ponovna NIAS prijava vodi na
 * stranicu odbijenog pristupa), a javni radi normalno. Nije Spring bean, da ga Boot ne bi
 * registrirao i kao servletski filter izvan lanaca.
 */
public class RestrictedSessionFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RestrictedSessionFilter.class);

    private final AccessRestrictionService accessRestriction;

    public RestrictedSessionFilter(AccessRestrictionService accessRestriction) {
        this.accessRestriction = accessRestriction;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (accessRestriction.isRestricted()) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (!accessRestriction.isSessionAllowed(auth)) {
                log.warn("Sesija prekinuta: korisnik nema pristup dok je pristup ograničen");
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
            }
        }
        chain.doFilter(request, response);
    }
}
