package com.str.backend.auth.access;

import com.str.backend.auth.access.AccessCheckController.AccessCheckRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AccessCheckControllerTest {

    private static final String ALLOWED = "39986540678";

    private static boolean check(boolean enabled, String identifier) {
        AccessCheckController controller = new AccessCheckController(
                new AccessRestrictionService(new AccessRestrictionProperties(enabled, Set.of(ALLOWED))));
        return controller.check(new AccessCheckRequest(identifier)).allowed();
    }

    @Test
    void restricted_listedOib_allowed() {
        assertThat(check(true, ALLOWED)).isTrue();
        assertThat(check(true, " " + ALLOWED + " ")).isTrue();
        assertThat(check(true, "HR 399-865-406-78")).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345678903", "AB1234567", "12345678901", ""})
    void restricted_unlistedOibOrForeignDocument_denied(String identifier) {
        assertThat(check(true, identifier)).isFalse();
    }

    @Test
    void restricted_missingIdentifier_denied() {
        assertThat(check(true, null)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345678903", "AB1234567", ALLOWED})
    void unrestricted_everythingAllowed(String identifier) {
        assertThat(check(false, identifier)).isTrue();
    }

    @Test
    void countyMode_anyValidOibGoesToNias_foreignDenied() {
        AccessCheckController controller = new AccessCheckController(new AccessRestrictionService(
                new AccessRestrictionProperties(true, Set.of(ALLOWED), "Splitsko-dalmatinska županija")));

        assertThat(controller.check(new AccessCheckRequest("12345678903")).allowed()).isTrue();
        assertThat(controller.check(new AccessCheckRequest("AB1234567")).allowed()).isFalse();
    }
}
