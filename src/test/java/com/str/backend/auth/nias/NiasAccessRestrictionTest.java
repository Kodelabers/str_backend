package com.str.backend.auth.nias;

import com.str.backend.auth.access.AccessRestrictionProperties;
import com.str.backend.auth.access.AccessRestrictionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.saml2.provider.service.authentication.DefaultSaml2AuthenticatedPrincipal;
import org.springframework.security.saml2.provider.service.authentication.Saml2Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Ograničen pristup: odlučuje OIB iz NIAS assertiona, a odbijeni ostaje bez sesije. */
class NiasAccessRestrictionTest {

    private static final String SUCCESS_URL = "https://str-eturizam.gov.hr/new-registration-number";
    private static final String DENIED_URL = "https://str-eturizam.gov.hr/access-denied";
    private static final String ALLOWED = "39986540678";

    private static AuthenticationSuccessHandler handler(boolean enabled) {
        NiasSamlProperties props = new NiasSamlProperties(true, null, null, null, null, null, null, null,
                SUCCESS_URL, null, null, null);
        return new NiasSamlConfig().authenticationSuccessHandler(props, null,
                new AccessRestrictionService(new AccessRestrictionProperties(enabled, Set.of(ALLOWED))));
    }

    private static Saml2Authentication niasLogin(String oib) {
        DefaultSaml2AuthenticatedPrincipal principal = new DefaultSaml2AuthenticatedPrincipal(
                "persistent-nameid", Map.of("oib", List.<Object>of(oib)));
        principal.setRelyingPartyRegistrationId(NiasSamlConfig.REGISTRATION_ID);
        return new Saml2Authentication(principal, "<saml2p:Response/>", List.of());
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void unlistedOib_deniedAndSessionInvalidated() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        request.setSession(session);
        request.setAttribute(NiasReturnTo.REQUEST_ATTR, "/moji-rb");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication auth = niasLogin("12345678903");
        SecurityContextHolder.getContext().setAuthentication(auth);

        handler(true).onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl()).isEqualTo(DENIED_URL);
        assertThat(session.isInvalid()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void loginWithoutOib_denied() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler(true).onAuthenticationSuccess(new MockHttpServletRequest(), response,
                new TestingAuthenticationToken("user", "n/a"));

        assertThat(response.getRedirectedUrl()).isEqualTo(DENIED_URL);
    }

    @Test
    void listedOib_continuesToApplication() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler(true).onAuthenticationSuccess(request, response, niasLogin(ALLOWED));

        assertThat(response.getRedirectedUrl()).isEqualTo(SUCCESS_URL);
        assertThat(session.isInvalid()).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    void restrictionDisabled_anyOibContinues() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler(false).onAuthenticationSuccess(new MockHttpServletRequest(), response, niasLogin("12345678903"));

        assertThat(response.getRedirectedUrl()).isEqualTo(SUCCESS_URL);
    }
}
