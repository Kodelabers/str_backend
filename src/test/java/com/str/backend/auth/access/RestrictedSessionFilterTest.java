package com.str.backend.auth.access;

import com.str.backend.auth.LessorPrincipal;
import com.str.backend.lessor.LessorEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.saml2.provider.service.authentication.DefaultSaml2AuthenticatedPrincipal;
import org.springframework.security.saml2.provider.service.authentication.Saml2Authentication;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Sesija nastala prije ograničenja (ili prije micanja OIB-a s popisa) prekida se na prvom zahtjevu. */
class RestrictedSessionFilterTest {

    private static final String ALLOWED = "39986540678";

    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpSession session = new MockHttpSession();
    private final MockFilterChain chain = new MockFilterChain();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void run(boolean enabled, Authentication auth) throws Exception {
        request.setSession(session);
        SecurityContextHolder.getContext().setAuthentication(auth);
        new RestrictedSessionFilter(new AccessRestrictionService(
                new AccessRestrictionProperties(enabled, Set.of(ALLOWED))))
                .doFilter(request, new MockHttpServletResponse(), chain);
    }

    private static Saml2Authentication niasSession(String oib) {
        DefaultSaml2AuthenticatedPrincipal principal = new DefaultSaml2AuthenticatedPrincipal(
                "persistent-nameid", Map.of("oib", List.<Object>of(oib)));
        return new Saml2Authentication(principal, "<saml2p:Response/>", List.of());
    }

    private static Authentication foreignSession() {
        LessorEntity entity = mock(LessorEntity.class);
        when(entity.getLessorId()).thenReturn(UUID.randomUUID());
        when(entity.getUsername()).thenReturn("stranac@example.com");
        LessorPrincipal principal = new LessorPrincipal(entity);
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    private void assertTerminated() {
        assertThat(session.isInvalid()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        // Zahtjev ide dalje kao anoniman — autorizacija odlučuje 401 ili javni sadržaj.
        assertThat(chain.getRequest()).isNotNull();
    }

    private void assertKept(Authentication auth) {
        assertThat(session.isInvalid()).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(auth);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void niasSession_unlistedOib_terminated() throws Exception {
        run(true, niasSession("12345678903"));
        assertTerminated();
    }

    @Test
    void niasSession_listedOib_kept() throws Exception {
        Authentication auth = niasSession(ALLOWED);
        run(true, auth);
        assertKept(auth);
    }

    @Test
    void foreignSession_terminatedWhileRestricted() throws Exception {
        run(true, foreignSession());
        assertTerminated();
    }

    @Test
    void restrictionDisabled_everySessionKept() throws Exception {
        Authentication auth = foreignSession();
        run(false, auth);
        assertKept(auth);
    }

    @Test
    void anonymousRequest_passesThrough() throws Exception {
        run(true, null);
        assertThat(session.isInvalid()).isFalse();
        assertThat(chain.getRequest()).isNotNull();
    }
}
