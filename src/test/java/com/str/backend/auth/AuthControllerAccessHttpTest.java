package com.str.backend.auth;

import com.str.backend.auth.access.AccessRestrictionConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Prijava stranca dok je pristup ograničen: stvarni HTTP 403, ne 500 iz općeg handlera iznimaka. */
@ActiveProfiles("test")
@WebMvcTest(AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(AccessRestrictionConfig.class)
@TestPropertySource(properties = "app.access-restriction.enabled=true")
class AuthControllerAccessHttpTest {

    @Autowired MockMvc mvc;
    @MockBean AuthenticationManager authenticationManager;
    @MockBean SessionIdentityResolver identityResolver;

    @Test
    void foreignLogin_restricted_is403() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"stranac@example.com\",\"password\":\"lozinka\"}"))
                .andExpect(status().isForbidden());
    }
}
