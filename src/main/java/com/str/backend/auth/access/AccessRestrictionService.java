package com.str.backend.auth.access;

import com.str.backend.auth.LessorPrincipal;
import com.str.backend.auth.nias.NiasOibExtractor;
import com.str.backend.common.Oib;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.saml2.provider.service.authentication.Saml2Authentication;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Tko se smije prijaviti dok je pristup ograničen ({@link AccessRestrictionProperties}).
 *
 * <p>Pravilo se provodi na backendu, ne samo na ulaznom polju početne: upisani OIB nije
 * identitet. Odlučuje OIB iz NIAS assertiona ({@code NiasSamlConfig} success handler), prijava
 * i registracija stranaca odbijaju se na svojim endpointima, a sesije nastale prije uključivanja
 * ograničenja ili izmjene popisa prekida {@link RestrictedSessionFilter}.
 */
public class AccessRestrictionService {

    /** Ruta frontenda na koju se šalje odbijeni korisnik. */
    public static final String DENIED_PATH = "/access-denied";

    private static final Logger log = LoggerFactory.getLogger(AccessRestrictionService.class);

    private final boolean enabled;
    private final Set<String> allowedOibs;

    public AccessRestrictionService(AccessRestrictionProperties props) {
        this.enabled = props.enabled();
        // Popis stiže izvana (Infodom): „HR" prefiks i razmaci unutar broja ne smiju tiho
        // isključiti OIB, pa se svodi na znamenke kao i upis na početnoj.
        this.allowedOibs = props.allowedOibs() == null ? Set.of() : props.allowedOibs().stream()
                .map(Oib::normalize)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());

        if (enabled) {
            // WARN, jer je produkcija na razini WARN: bez ovoga se iz loga ne vidi je li
            // ograničenje uopće uključeno i koliko je OIB-a stiglo iz konfiguracije.
            log.warn("Pristup ograničen: dopušteno {} OIB-a, prijava i registracija stranaca zatvorene",
                    allowedOibs.size());
            long invalid = allowedOibs.stream().filter(oib -> !Oib.isValid(oib)).count();
            if (invalid > 0) {
                log.warn("Pristup ograničen: {} unosa na popisu dopuštenih nije ispravan OIB", invalid);
            }
        }
    }

    public boolean isRestricted() {
        return enabled;
    }

    public boolean isOibAllowed(String oib) {
        return !enabled || (oib != null && allowedOibs.contains(oib.trim()));
    }

    public boolean isForeignAccessAllowed() {
        return !enabled;
    }

    /**
     * Smije li postojeća sesija ostati: NIAS sesija samo s OIB-om s popisa, sesija stranca
     * ({@link LessorPrincipal}) ne dok je pristup ograničen. Ostalo (anonimno) prolazi.
     */
    public boolean isSessionAllowed(Authentication auth) {
        if (!enabled || auth == null) {
            return true;
        }
        if (auth instanceof Saml2Authentication) {
            return isOibAllowed(NiasOibExtractor.extractOib(auth).orElse(null));
        }
        return !(auth.getPrincipal() instanceof LessorPrincipal);
    }

    /** Prijava i registracija stranih korisnika: 403 dok je pristup ograničen. */
    public void requireForeignAccessAllowed() {
        if (!isForeignAccessAllowed()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "access.restricted");
        }
    }
}
