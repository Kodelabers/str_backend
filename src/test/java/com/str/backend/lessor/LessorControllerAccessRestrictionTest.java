package com.str.backend.lessor;

import com.str.backend.address.CountryRepository;
import com.str.backend.auth.access.AccessRestrictionProperties;
import com.str.backend.auth.access.AccessRestrictionService;
import com.str.backend.captcha.AltchaService;
import com.str.backend.categorization.CategorizationDecisionService;
import com.str.backend.objection.SuspensionObjectionService;
import com.str.backend.registration.ReissueService;
import com.str.backend.rn.RnRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/** Dok je pristup ograničen, registracija stranaca je zatvorena prije CAPTCHA-e i upisa. */
class LessorControllerAccessRestrictionTest {

    private final LessorRegistrationService registrationService = mock(LessorRegistrationService.class);
    private final LessorRepository lessorRepository = mock(LessorRepository.class);
    private final AltchaService altchaService = mock(AltchaService.class);

    private final LessorController controller = new LessorController(
            registrationService,
            lessorRepository,
            mock(LessorDocumentRepository.class),
            mock(CountryRepository.class),
            mock(RnRepository.class),
            mock(LessorRnActionService.class),
            altchaService,
            mock(ReissueService.class),
            mock(CategorizationDecisionService.class),
            mock(SuspensionObjectionService.class),
            new AccessRestrictionService(new AccessRestrictionProperties(true, Set.of("39986540678"))));

    @Test
    void register_restricted_forbidden() {
        assertThatThrownBy(() -> controller.register(new LessorRegistrationRequest(), "altcha"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        verifyNoInteractions(altchaService, registrationService);
    }

    @Test
    void emailCheck_restricted_forbidden() {
        assertThatThrownBy(() -> controller.checkEmail("stranac@example.com"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        verifyNoInteractions(lessorRepository);
    }
}
