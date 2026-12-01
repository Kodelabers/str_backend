package com.str.backend.auth.access;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cijeli put kao na okolini: popis iz propertyja (kako ga daje env) → JSON zahtjev → odgovor. */
@ActiveProfiles("test")
@WebMvcTest(AccessCheckController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(AccessRestrictionConfig.class)
@TestPropertySource(properties = {
        "app.access-restriction.enabled=true",
        "app.access-restriction.allowed-oibs=06137847424,32943380091"})
class AccessCheckHttpTest {

    @Autowired MockMvc mvc;

    private void expect(String identifier, boolean allowed) throws Exception {
        mvc.perform(post("/api/access/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + identifier + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(allowed));
    }

    @Test
    void listedOibs_allowed() throws Exception {
        expect("06137847424", true);
        expect("32943380091", true);
    }

    @Test
    void unlistedOibAndForeignDocument_denied() throws Exception {
        expect("39986540678", false);
        expect("AB1234567", false);
    }
}
