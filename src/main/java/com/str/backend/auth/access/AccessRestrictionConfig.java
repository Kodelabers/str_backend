package com.str.backend.auth.access;

import com.str.backend.lessor.SubjectProfileService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Optional;

/**
 * Registrira {@link AccessRestrictionProperties} i {@link AccessRestrictionService}; projekt nema
 * {@code @ConfigurationPropertiesScan}. Uvoze ga lanci sigurnosti ({@code SecurityConfig},
 * {@code NiasSecurityConfig}), pa i testni slice koji uveze lanac dobije pravi servis.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AccessRestrictionProperties.class)
public class AccessRestrictionConfig {

    /**
     * Županija prebivališta dohvaća se lijeno: {@link SubjectProfileService} nije u testnim
     * slice-ovima koji uvoze lanac sigurnosti, a i inače se treba tek u načinu po županiji. Bez
     * njega je županija nepoznata, dakle pristup odbijen.
     */
    @Bean
    public AccessRestrictionService accessRestrictionService(AccessRestrictionProperties props,
                                                             ObjectProvider<SubjectProfileService> profiles) {
        return new AccessRestrictionService(props, oib -> {
            SubjectProfileService service = profiles.getIfAvailable();
            return service == null ? Optional.empty() : service.residenceCounty(oib);
        });
    }
}
