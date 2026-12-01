package com.str.backend.auth.access;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

import java.util.Set;

/**
 * Ograničen pristup sustavu (produkcija prije javnog puštanja). Prijava i registracija stranih
 * korisnika (bez OIB-a) zatvorene su u oba načina; NIAS prijava prolazi:
 * <ul>
 *   <li>po popisu OIB-a ({@code allowedOibs}), ili</li>
 *   <li>po županiji prebivališta iz OIB sustava ({@code allowedCounty}) — kad je zadana, popis
 *       OIB-a se ne koristi.</li>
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
