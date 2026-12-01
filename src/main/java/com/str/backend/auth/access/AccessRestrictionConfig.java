package com.str.backend.auth.access;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registrira {@link AccessRestrictionProperties} i {@link AccessRestrictionService}; projekt nema
 * {@code @ConfigurationPropertiesScan}. Uvoze ga lanci sigurnosti ({@code SecurityConfig},
 * {@code NiasSecurityConfig}), pa i testni slice koji uveze lanac dobije pravi servis.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AccessRestrictionProperties.class)
public class AccessRestrictionConfig {

    @Bean
    public AccessRestrictionService accessRestrictionService(AccessRestrictionProperties props) {
        return new AccessRestrictionService(props);
    }
}
