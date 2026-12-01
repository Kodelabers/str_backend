package com.str.backend.lessor;

import com.str.backend.common.Oib;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class NotOibValidator implements ConstraintValidator<NotOib, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        return !Oib.isValid(normalize(value));
    }

    /** Vidi {@link Oib#normalize(String)}. */
    static String normalize(String value) {
        return Oib.normalize(value);
    }
}
