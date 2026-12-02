package com.str.backend.auth.access;

import com.str.backend.auth.nias.NiasOibExtractor;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Provodi ograničen pristup nad postojećom sesijom.
 *
 * <p><b>Popis OIB-a i stranci:</b> prekida sesiju nastalu prije uključivanja ograničenja ili prije
 * nego što je OIB maknut s popisa. Sesije su u JDBC tablici pa prežive restart, a provjera pri
 * prijavi ({@code NiasSamlConfig}) ih ne vidi. Zahtjev nastavlja kao anoniman: zaštićeni endpoint
 * vraća 401 (a ponovna NIAS prijava vodi na stranicu odbijenog pristupa), javni radi normalno.
 *
 * <p><b>Županija prebivališta</b> (uz koju i dalje prolazi OIB s popisa): provjerava se na prvom
 * zahtjevu nakon NIAS prijave (pri samoj prijavi OIB sustav sesiju još ne vidi), a ishod se pamti u
 * sesiji uz OIB. Odbijenom se sesija
 * poništava i odgovara se izravno — poziv iz frontenda dobiva 403 s {@code detail=access.restricted},
 * po kojem frontend vodi na {@code /access-denied}; navigacija preglednika preusmjerenje onamo.
 * Zahtjev se ne pušta dalje
 * kao anoniman, jer bi frontend na 401 ponovo pokrenuo NIAS prijavu, NIAS bi ga zbog SSO-a odmah
 * vratio, i tako u krug.
 *
 * <p>Stoji ispred {@code AnonymousAuthenticationFilter}. Nije Spring bean, da ga Boot ne bi
 * registrirao i kao servletski filter izvan lanaca.
 */
public class RestrictedSessionFilter extends OncePerRequestFilter {

    /** OIB i županija za koje je prebivalište već potvrđeno u ovoj sesiji (v. countyCheckKey). */
    static final String COUNTY_CHECKED = RestrictedSessionFilter.class.getName() + ".countyChecked";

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
                terminate(request);
            } else if (accessRestriction.requiresCountyCheck(auth) && !countyAllowed(request, auth)) {
                terminate(request);
                deny(request, response);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private boolean countyAllowed(HttpServletRequest request, Authentication auth) {
        String oib = NiasOibExtractor.extractOib(auth).orElse(null);
        // Popis se provjerava na svakom zahtjevu i ne pamti se: OIB maknut s popisa gubi pristup
        // odmah, a ne tek kad sesija istekne.
        if (accessRestriction.isListed(oib)) {
            return true;
        }
        HttpSession session = request.getSession(false);
        String key = accessRestriction.countyCheckKey(oib);
        if (session != null && key.equals(session.getAttribute(COUNTY_CHECKED))) {
            return true;
        }
        if (!accessRestriction.isResidenceCountyAllowed(oib)) {
            return false;
        }
        if (session != null) {
            session.setAttribute(COUNTY_CHECKED, key);
        }
        return true;
    }

    private static void terminate(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    private static void deny(HttpServletRequest request, HttpServletResponse response) throws IOException {
        // Navigacija preglednika (traži HTML) ide na stranicu — i pod /api/, npr. povratak s FINA
        // navigacijske trake. Pozivi iz frontenda (axios: application/json) dobivaju 403.
        String accept = request.getHeader("Accept");
        if (accept != null && accept.contains(MediaType.TEXT_HTML_VALUE)) {
            response.sendRedirect(request.getContextPath() + AccessRestrictionService.DENIED_PATH);
            return;
        }
        // Isti oblik kao ResponseStatusException(403, DENIED_CODE) s prijave stranaca (ProblemDetail).
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Forbidden\",\"status\":403,"
                + "\"detail\":\"" + AccessRestrictionService.DENIED_CODE + "\"}");
    }
}
