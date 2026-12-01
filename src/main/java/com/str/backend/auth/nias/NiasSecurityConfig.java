package com.str.backend.auth.nias;

import com.str.backend.auth.access.AccessRestrictionConfig;
import com.str.backend.auth.access.AccessRestrictionService;
import com.str.backend.auth.access.RestrictedSessionFilter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrationRepository;
import org.springframework.security.saml2.provider.service.web.authentication.OpenSaml4AuthenticationRequestResolver;
import org.springframework.security.saml2.provider.service.web.authentication.logout.Saml2LogoutRequestResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.net.URI;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "nias.saml.enabled", havingValue = "true")
@EnableConfigurationProperties(NiasSamlProperties.class)
@Import(AccessRestrictionConfig.class)
public class NiasSecurityConfig {

    /** API pozivi — bez sesije dobivaju 401 umjesto preusmjerenja na NIAS prijavu. */
    static final RequestMatcher API_REQUESTS =
            request -> request.getRequestURI().startsWith(request.getContextPath() + "/api/");

    @Bean
    @Order(1)
    public SecurityFilterChain niasSecurityFilterChain(
            HttpSecurity http,
            OpenSaml4AuthenticationRequestResolver authenticationRequestResolver,
            AuthenticationSuccessHandler authenticationSuccessHandler,
            AuthenticationFailureHandler niasAuthenticationFailureHandler,
            RelyingPartyRegistrationRepository registrations,
            Saml2LogoutRequestResolver niasLogoutRequestResolver,
            NiasSamlProperties props,
            AccessRestrictionService accessRestriction) throws Exception {

        String logoutPath = URI.create(props.sloUrl()).getPath();

        http
                .securityMatcher(
                        "/api/generateRegistrationNumber",
                        "/api/generateRegistrationNumber/**",
                        "/api/drafts/**",
                        "/api/nias/**",
                        "/saml2/**",
                        "/login/saml2/**",
                        "/logout/saml2/**")
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .csrf(csrf -> csrf.disable())
                .cors(cors -> {})
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/error", "/login", "/saml2/**", "/login/saml2/**", "/logout/saml2/**")
                        .permitAll()
                        // Povratak iz FINA navigacijske trake dolazi punom navigacijom preglednika:
                        // bez sesije mora dobiti preusmjerenje na frontend, ne golu 401 stranicu.
                        // Identitet i state provjerava NavigationBarService.
                        .requestMatchers(NavigationBarService.CHANGE_ENTITY_PATH)
                        .permitAll()
                        .anyRequest().authenticated())
                // Ograničen pristup: sesiju koja ga više nema prekida prije autorizacije, pa API
                // dobije 401, a ponovna NIAS prijava završi na stranici odbijenog pristupa.
                .addFilterBefore(new RestrictedSessionFilter(accessRestriction), AnonymousAuthenticationFilter.class)
                // API bez sesije → 401, ne 302 na /saml2/authenticate/nias. saml2Login bi inače
                // preusmjeravao i API pozive, pa bi fetch pratio preusmjerenje i završio na HTML-u
                // NIAS-a ili na CORS grešci, a frontend ne bi mogao razlikovati „nisi prijavljen" od
                // kvara. Prijava se pokreće navigacijom na /saml2/**, koja ovdje nije pogođena.
                // Redoslijed je bitan: ExceptionHandlingConfigurer drži ulazne točke u redoslijedu
                // registracije, a ova se registrira ovdje, prije nego saml2Login u init() doda svoju
                // (LoginUrlAuthenticationEntryPoint) — pa za /api/** pobjeđuje ova.
                .exceptionHandling(eh -> eh.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), API_REQUESTS))
                // NAPOMENA: Saml2AuthenticationRequestRepository se ovdje NE postavlja jer
                // Saml2LoginConfigurer sam traži takav bean u kontekstu (getBeanOrNull) i ubacuje
                // ga u Saml2WebSsoAuthenticationFilter, Saml2WebSsoAuthenticationRequestFilter i
                // OpenSamlAuthenticationTokenConverter. Uvijek postoji točno jedan: database uz
                // nias.saml.request-store=database, inače sesijski — oba pamte ?returnTo= (vidi
                // NiasAuthenticationRequestStoreConfig, NiasReturnTo).
                .saml2Login(saml -> saml
                        .relyingPartyRegistrationRepository(registrations)
                        .authenticationRequestResolver(authenticationRequestResolver)
                        .successHandler(authenticationSuccessHandler)
                        .failureHandler(niasAuthenticationFailureHandler))
                // Spec korak 12: nakon što Saml2LogoutResponseFilter obradi NIAS-ov LogoutResponse
                // (korak 11), korisnik završi ovdje. Bez ovoga bi Spring vodio na default
                // /login?logout — ruta koja u SPA-u ne postoji.
                // NAPOMENA: SP-initiated slanje LogoutRequesta obavlja Saml2RelyingPartyInitiatedLogoutFilter
                // (zaseban filter, koristi niasLogoutRequestResolver) pa ga ovo ne dira.
                .logout(logout -> logout.logoutSuccessUrl(props.logoutRedirectUrl()))
                .saml2Logout(logout -> logout
                        .logoutUrl(logoutPath)
                        .logoutRequest(request -> request.logoutRequestResolver(niasLogoutRequestResolver)));

        return http.build();
    }
}
