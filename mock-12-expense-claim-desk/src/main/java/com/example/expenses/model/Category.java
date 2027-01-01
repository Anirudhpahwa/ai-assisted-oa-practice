package com.example.expenses.model;

import java.util.Locale;
import java.util.Optional;

/** Expense categories and the most one line of each may cost, in cents. */
public enum Category {
    MEAL(7500), TRAVEL(50000), LODGING(30000), OTHER(10000);

    private final long capCents;

    Category(long capCents) {
        this.capCents = capCents;
    }

    public long getCapCents() {
        return capCents;
    }

    public static Optional<Category> parse(String raw) {
        try {
            return Optional.of(valueOf(raw.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
