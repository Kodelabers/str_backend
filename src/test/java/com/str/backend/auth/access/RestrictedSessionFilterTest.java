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
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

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

    // --- Županija prebivališta ---

    private static final String SDZ = "Splitsko-dalmatinska županija";

    private final AtomicInteger countyLookups = new AtomicInteger();

    private AccessRestrictionService countyRestriction(Set<String> listed, Optional<String> residence) {
        return new AccessRestrictionService(new AccessRestrictionProperties(true, listed, SDZ), oib -> {
            countyLookups.incrementAndGet();
            return residence;
        });
    }

    private MockHttpServletResponse runCounty(String uri, Authentication auth, Optional<String> residence)
            throws Exception {
        return runCounty(uri, auth, countyRestriction(Set.of(ALLOWED), residence));
    }

    private MockHttpServletResponse runCounty(String uri, Authentication auth, AccessRestrictionService restriction)
            throws Exception {
        request.setRequestURI(uri);
        request.setSession(session);
        SecurityContextHolder.getContext().setAuthentication(auth);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new RestrictedSessionFilter(restriction).doFilter(request, response, chain);
        return response;
    }

    private static String checkedKey(String oib, String county) {
        return new AccessRestrictionService(new AccessRestrictionProperties(true, Set.of(), county))
                .countyCheckKey(oib);
    }

    @Test
    void county_residentOfAllowedCounty_keptAndRememberedInSession() throws Exception {
        Authentication auth = niasSession("12345678903");

        runCounty("/api/auth/me", auth, Optional.of(SDZ));

        assertKept(auth);
        assertThat(session.getAttribute(RestrictedSessionFilter.COUNTY_CHECKED))
                .isEqualTo(checkedKey("12345678903", SDZ));
        assertThat(countyLookups).hasValue(1);
    }

    @Test
    void county_listedOib_keptEvenFromOtherCounty_notRemembered() throws Exception {
        Authentication auth = niasSession(ALLOWED);

        runCounty("/api/auth/me", auth, Optional.of("Grad Zagreb"));

        assertKept(auth);
        assertThat(countyLookups).hasValue(0);
        // Popis se ne pamti u sesiji, da micanje s popisa djeluje odmah.
        assertThat(session.getAttribute(RestrictedSessionFilter.COUNTY_CHECKED)).isNull();
    }

    @Test
    void county_oibRemovedFromList_deniedOnNextRequest() throws Exception {
        Authentication auth = niasSession(ALLOWED);
        runCounty("/api/auth/me", auth, Optional.of("Grad Zagreb"));
        assertKept(auth);

        // Isti OIB, popis bez njega (env promijenjen, backend restartan, sesija preživjela u JDBC-u).
        MockHttpServletResponse response = runCounty("/api/auth/me", auth,
                countyRestriction(Set.of(), Optional.of("Grad Zagreb")));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void county_rememberedOib_noSecondLookup() throws Exception {
        session.setAttribute(RestrictedSessionFilter.COUNTY_CHECKED, checkedKey("12345678903", SDZ));
        Authentication auth = niasSession("12345678903");

        runCounty("/api/auth/me", auth, Optional.empty());

        assertKept(auth);
        assertThat(countyLookups).hasValue(0);
    }

    @Test
    void county_rememberedUnderOtherCounty_checkedAgain() throws Exception {
        // Zapamćeno dok je u env-u bila druga županija.
        session.setAttribute(RestrictedSessionFilter.COUNTY_CHECKED, checkedKey("12345678903", "Grad Zagreb"));

        MockHttpServletResponse response = runCounty("/api/auth/me", niasSession("12345678903"), Optional.of("Grad Zagreb"));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(countyLookups).hasValue(1);
    }

    @Test
    void county_rememberedForOtherOib_checkedAgain() throws Exception {
        session.setAttribute(RestrictedSessionFilter.COUNTY_CHECKED, checkedKey("69771812341", SDZ));

        MockHttpServletResponse response = runCounty("/api/auth/me", niasSession("12345678903"), Optional.of("Grad Zagreb"));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(countyLookups).hasValue(1);
    }

    @Test
    void county_otherCounty_api403WithCode_sessionInvalidated_chainStopped() throws Exception {
        MockHttpServletResponse response = runCounty("/api/auth/me", niasSession("12345678903"), Optional.of("Grad Zagreb"));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("\"detail\":\"access.restricted\"");
        assertThat(session.isInvalid()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        // Ne smije dalje kao anoniman: frontend bi na 401 ponovo pokrenuo NIAS prijavu (SSO → petlja).
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void county_unknown_denied() throws Exception {
        MockHttpServletResponse response = runCounty("/api/nias/subject", niasSession("12345678903"), Optional.empty());

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void county_deniedBrowserNavigation_redirectedToDeniedPage() throws Exception {
        // Povratak s FINA navigacijske trake: puna navigacija preglednika, iako pod /api/.
        request.addHeader("Accept", "text/html,application/xhtml+xml,*/*;q=0.8");
        MockHttpServletResponse response = runCounty("/api/nias/acting-subject/change-entity",
                niasSession("12345678903"), Optional.of("Grad Zagreb"));

        assertThat(response.getRedirectedUrl()).isEqualTo(AccessRestrictionService.DENIED_PATH);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void county_foreignSession_stillTerminated() throws Exception {
        runCounty("/api/lessor/profile", foreignSession(), Optional.of(SDZ));

        assertTerminated();
        assertThat(countyLookups).hasValue(0);
    }
}
