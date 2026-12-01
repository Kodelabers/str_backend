package com.str.backend.auth;

import com.str.backend.auth.access.AccessRestrictionProperties;
import com.str.backend.auth.access.AccessRestrictionService;
import com.str.backend.auth.dto.LoginRequest;
import com.str.backend.auth.dto.MeResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AuthControllerTest {

    private final AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
    private final SessionIdentityResolver identityResolver = mock(SessionIdentityResolver.class);
    private final AuthController controller = new AuthController(authenticationManager, identityResolver,
            new AccessRestrictionService(new AccessRestrictionProperties(false, null)));

    @Test
    void login_restrictedAccess_forbidden_withoutAuthenticating() {
        AuthController restricted = new AuthController(authenticationManager, identityResolver,
                new AccessRestrictionService(new AccessRestrictionProperties(true, Set.of("39986540678"))));

        assertThatThrownBy(() -> restricted.login(new LoginRequest("stranac@example.com", "lozinka"),
                new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        verifyNoInteractions(authenticationManager);
    }

    /**
     * Regresija: {@code /api/auth/me} je prije slijepo castao principal u {@code LessorPrincipal}
     * i pucao 500 pod NIAS ({@code Saml2Authentication}) sesijom. Sad samo delegira na resolver
     * bez castanja — bilo koji {@link Authentication} prolazi.
     */
    @Test
    void me_delegatesToResolver_withoutCastingPrincipal() {
        Authentication niasSession = mock(Authentication.class);
        MeResponse expected = new MeResponse("NIAS", "12345678901", null, null, "Ivan", "Horvat", "NAJMODAVAC", null);
        when(identityResolver.resolve(niasSession)).thenReturn(expected);

        ResponseEntity<MeResponse> response = controller.me(niasSession);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(expected);
    }
}
