package com.example.expenses.model;

import java.util.Locale;
import java.util.Optional;

public enum ClaimStatus {
    DRAFT, SUBMITTED, APPROVED, REJECTED, PAID;

    public static Optional<ClaimStatus> parse(String raw) {
        try {
            return Optional.of(valueOf(raw.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
