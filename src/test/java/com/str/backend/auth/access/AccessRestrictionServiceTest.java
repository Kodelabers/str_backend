package com.str.backend.auth.access;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccessRestrictionServiceTest {

    private static final String ALLOWED = "39986540678";
    private static final String OTHER = "12345678903";

    private static AccessRestrictionService service(boolean enabled, Set<String> oibs) {
        return new AccessRestrictionService(new AccessRestrictionProperties(enabled, oibs));
    }

    @Test
    void disabled_allowsEveryone() {
        AccessRestrictionService s = service(false, null);

        assertThat(s.isOibAllowed(OTHER)).isTrue();
        assertThat(s.isOibAllowed(null)).isTrue();
        assertThat(s.isForeignAccessAllowed()).isTrue();
        assertThatCode(s::requireForeignAccessAllowed).doesNotThrowAnyException();
    }

    @Test
    void enabled_allowsOnlyListedOibs() {
        AccessRestrictionService s = service(true, Set.of(ALLOWED));

        assertThat(s.isOibAllowed(ALLOWED)).isTrue();
        assertThat(s.isOibAllowed(" " + ALLOWED + " ")).isTrue();
        assertThat(s.isOibAllowed(OTHER)).isFalse();
        // NIAS prijava bez OIB-a u assertionu (npr. eIDAS) ne prolazi.
        assertThat(s.isOibAllowed(null)).isFalse();
    }

    @Test
    void enabled_normalizesConfiguredOibs() {
        // Popis stiže izvana: „HR" prefiks i razdjelnici ne smiju tiho isključiti OIB.
        AccessRestrictionService s = service(true, Set.of("HR 399-865-406-78", " 12345678903 ", "", "  "));

        assertThat(s.isOibAllowed(ALLOWED)).isTrue();
        assertThat(s.isOibAllowed(OTHER)).isTrue();
        assertThat(s.isOibAllowed("")).isFalse();
    }

    @Test
    void enabled_emptyList_failsClosed() {
        AccessRestrictionService s = service(true, null);

        assertThat(s.isOibAllowed(ALLOWED)).isFalse();
    }

    @Test
    void enabled_closesForeignLoginAndRegistration() {
        AccessRestrictionService s = service(true, Set.of(ALLOWED));

        assertThat(s.isForeignAccessAllowed()).isFalse();
        assertThatThrownBy(s::requireForeignAccessAllowed)
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }
}
