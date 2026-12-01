package com.str.backend.auth.access;

import com.str.backend.common.Oib;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ulazni korak početne: smije li upisani OIB ili broj isprave dalje. Samo rano upozorenje
 * korisniku — stvarnu provjeru radi NIAS success handler nad OIB-om iz assertiona.
 *
 * <p>POST, a ne GET: OIB ne smije završiti u URL-u (access logovi).
 */
@RestController
@RequestMapping("/api/access")
public class AccessCheckController {

    private final AccessRestrictionService accessRestriction;

    public AccessCheckController(AccessRestrictionService accessRestriction) {
        this.accessRestriction = accessRestriction;
    }

    /**
     * @param identifier OIB (u bilo kojem zapisu, v. {@link Oib#normalize}) ili broj isprave
     */
    public record AccessCheckRequest(String identifier) {
    }

    public record AccessCheckResponse(boolean allowed) {
    }

    @PostMapping("/check")
    public AccessCheckResponse check(@RequestBody AccessCheckRequest body) {
        String identifier = body.identifier() == null ? "" : Oib.normalize(body.identifier());
        // Isti uvjet kao u odluci frontenda: valjan OIB ide na NIAS, sve ostalo je stranac.
        boolean allowed = Oib.isValid(identifier)
                ? accessRestriction.isOibAllowed(identifier)
                : accessRestriction.isForeignAccessAllowed();
        return new AccessCheckResponse(allowed);
    }
}
