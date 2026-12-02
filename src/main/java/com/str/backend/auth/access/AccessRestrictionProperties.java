package com.str.backend.auth.access;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

import java.util.Set;

/**
 * Ograničen pristup sustavu (produkcija prije javnog puštanja). Prijava i registracija stranih
 * korisnika (bez OIB-a) zatvorene su; NIAS prijava prolazi kad vrijedi bar jedno:
 * <ul>
 *   <li>OIB je na popisu ({@code allowedOibs}), ili</li>
 *   <li>prebivalište po OIB sustavu je u zadanoj županiji ({@code allowedCounty}).</li>
 * </ul>
 *
 * @param enabled       uključuje ograničenje; isključeno znači da nema ograničenja
 * @param allowedOibs   dopušteni OIB-i (u propertyju odvojeni zarezom); prazan popis uz uključeno
 *                      ograničenje i bez županije znači da se nitko ne može prijaviti
 * @param allowedCounty županija prebivališta koja smije ući, npr. „Splitsko-dalmatinska županija"
 */
@ConfigurationProperties("app.access-restriction")
public record AccessRestrictionProperties(boolean enabled, Set<String> allowedOibs, String allowedCounty) {

    @ConstructorBinding
    public AccessRestrictionProperties {
    }

    /** Samo popis OIB-a, bez županije. */
    public AccessRestrictionProperties(boolean enabled, Set<String> allowedOibs) {
        this(enabled, allowedOibs, null);
    }
}
