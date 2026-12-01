package com.str.backend.auth.access;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Set;

/**
 * Ograničen pristup sustavu (produkcija prije javnog puštanja): prijaviti se smiju samo OIB-i s
 * popisa, a prijava i registracija stranih korisnika (bez OIB-a) zatvorene su.
 *
 * @param enabled     uključuje ograničenje; isključeno znači da nema ograničenja
 * @param allowedOibs dopušteni OIB-i (u propertyju odvojeni zarezom); prazan popis uz uključeno
 *                    ograničenje znači da se nitko ne može prijaviti
 */
@ConfigurationProperties("app.access-restriction")
public record AccessRestrictionProperties(boolean enabled, Set<String> allowedOibs) {
}
