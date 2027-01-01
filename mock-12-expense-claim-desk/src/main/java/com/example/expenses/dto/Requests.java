package com.example.expenses.dto;

public final class Requests {

    private Requests() {
    }

    public record CreateClaim(String title) {
    }

    public record AddLine(String category, String description, Long amountCents, String spentOn,
                          String receiptNo) {
    }

    public record Decide(String decision, String note) {
    }
}
