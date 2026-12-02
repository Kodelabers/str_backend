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

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tko se smije prijaviti dok je pristup ograničen ({@link AccessRestrictionProperties}).
 *
 * <p>Pravilo se provodi na backendu, ne samo na ulaznom polju početne: upisani OIB nije
 * identitet. Odlučuje OIB iz NIAS assertiona, prijava i registracija stranaca odbijaju se na
 * svojim endpointima, a sesiju koja pristup nema prekida {@link RestrictedSessionFilter}.
 *
 * <p>Bez županije <b>popis OIB-a</b> se provjerava pri prijavi ({@code NiasSamlConfig} success
 * handler). Sa županijom prolazi OIB s popisa <b>ili</b> prebivalište u njoj — a županija se ne može
 * provjeriti pri prijavi: OIB sustav ({@code str-internal-api}) čita našu sesiju iz zajedničke
 * tablice, a nova sesija u nju stiže tek na kraju zahtjeva prijave. Zato oboje tada provjerava
 * {@link RestrictedSessionFilter} na prvom sljedećem zahtjevu.
 */
public class AccessRestrictionService {

    /** Ruta frontenda na koju se šalje odbijeni korisnik. */
    public static final String DENIED_PATH = "/access-denied";

    /** {@code detail} odgovora 403 po kojem frontend prepoznaje odbijen pristup. */
    public static final String DENIED_CODE = "access.restricted";

    private static final Logger log = LoggerFactory.getLogger(AccessRestrictionService.class);

    private final boolean enabled;
    private final Set<String> allowedOibs;
    private final String allowedCounty;
    private final Function<String, Optional<String>> residenceCounty;

    /** Bez izvora županije — za popis OIB-a i testove. */
    public AccessRestrictionService(AccessRestrictionProperties props) {
        this(props, oib -> Optional.empty());
    }

    /**
     * @param residenceCounty županija prebivališta po OIB-u (OIB sustav); prazno kad je nema ili
     *                        registar nije dostupan
     */
    public AccessRestrictionService(AccessRestrictionProperties props,
                                    Function<String, Optional<String>> residenceCounty) {
        this.enabled = props.enabled();
        // Popis stiže izvana (Infodom): „HR" prefiks i razmaci unutar broja ne smiju tiho
        // isključiti OIB, pa se svodi na znamenke kao i upis na početnoj.
        this.allowedOibs = props.allowedOibs() == null ? Set.of() : props.allowedOibs().stream()
                .map(Oib::normalize)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        String county = normalizeCounty(props.allowedCounty());
        this.allowedCounty = county.isEmpty() ? null : county;
        this.residenceCounty = residenceCounty;

        if (enabled) {
            // WARN, jer je produkcija na razini WARN: bez ovoga se iz loga ne vidi koji je način
            // uključen i što je stiglo iz konfiguracije.
            if (allowedCounty != null) {
                log.warn("Pristup ograničen: {} OIB-a s popisa ili prebivalište u županiji '{}',"
                        + " prijava i registracija stranaca zatvorene", allowedOibs.size(),
                        props.allowedCounty().trim());
            } else {
                log.warn("Pristup ograničen: dopušteno {} OIB-a, prijava i registracija stranaca zatvorene",
                        allowedOibs.size());
            }
            long invalid = allowedOibs.stream().filter(oib -> !Oib.isValid(oib)).count();
            if (invalid > 0) {
                log.warn("Pristup ograničen: {} unosa na popisu dopuštenih nije ispravan OIB", invalid);
            }
        }
    }

    public boolean isRestricted() {
        return enabled;
    }

    /** Uz popis OIB-a prolazi i svatko s prebivalištem u dopuštenoj županiji. */
    public boolean isCountyMode() {
        return enabled && allowedCounty != null;
    }

    /**
     * Smije li OIB na NIAS prijavu. U načinu po županiji svaki OIB smije — županija se zna tek
     * nakon prijave ({@link #isResidenceCountyAllowed}).
     */
    public boolean isOibAllowed(String oib) {
        if (!enabled) {
            return true;
        }
        if (oib == null || oib.isBlank()) {
            return false;
        }
        return isCountyMode() || isListed(oib);
    }

    public boolean isForeignAccessAllowed() {
        return !enabled;
    }

    /**
     * Smije li postojeća sesija ostati: NIAS sesija samo s dopuštenim OIB-om, sesija stranca
     * ({@link LessorPrincipal}) ne dok je pristup ograničen. Ostalo (anonimno) prolazi. Županiju
     * ovo ne provjerava ({@link #requiresCountyCheck}).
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

    /** NIAS sesija u načinu po županiji — službenici jednako kao iznajmljivači. */
    public boolean requiresCountyCheck(Authentication auth) {
        return isCountyMode() && auth instanceof Saml2Authentication;
    }

    /** Je li OIB na popisu dopuštenih — u načinu po županiji prolazi bez upita u OIB sustav. */
    public boolean isListed(String oib) {
        return enabled && oib != null && allowedOibs.contains(oib.trim());
    }

    /**
     * Ključ pod kojim se u sesiji pamti da je OIB prošao provjeru županije. Nosi i županiju: sesije
     * prežive restart (JDBC), pa ishod za staru županiju ne smije vrijediti nakon promjene env-a.
     */
    public String countyCheckKey(String oib) {
        return oib + "|" + allowedCounty;
    }

    /**
     * Prebiva li osoba u dopuštenoj županiji (za OIB koji nije na popisu). Nepoznata županija (OIB
     * sustav nedostupan, bez adrese, općina se ne može odrediti) znači odbijanje.
     */
    public boolean isResidenceCountyAllowed(String oib) {
        if (!isCountyMode()) {
            return true;
        }
        Optional<String> county = oib == null ? Optional.empty() : residenceCounty.apply(oib);
        boolean allowed = county.map(c -> normalizeCounty(c).equals(allowedCounty)).orElse(false);
        if (!allowed) {
            log.warn("Pristup odbijen po županiji prebivališta: {}", county
                    .map(c -> "zupanija='" + c + "'")
                    .orElse("županija nepoznata (OIB sustav bez adrese ili nedostupan)"));
        }
        return allowed;
    }

    /** Prijava i registracija stranih korisnika: 403 dok je pristup ograničen. */
    public void requireForeignAccessAllowed() {
        if (!isForeignAccessAllowed()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, DENIED_CODE);
        }
    }

    /**
     * Naziv županije za usporedbu: DGU ga piše „Splitsko-dalmatinska županija", a u env se lako
     * upiše bez „županija", verzalom ili bez dijakritika. Riječ „županija" se miče po završetku
     * „upanija", ne po „ž": stigne li env u krivom kodiranju („Å¾upanija"), usporedba bi inače
     * tiho odbila svakoga.
     */
    static String normalizeCounty(String county) {
        if (county == null) {
            return "";
        }
        return county.toLowerCase(Locale.ROOT)
                .replaceAll("\\S*upanija", "")
                .replaceAll("[\\s\\-]+", " ")
                .trim();
    }
}
