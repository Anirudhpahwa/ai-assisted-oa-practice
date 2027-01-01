package com.example.expenses.dto;

import com.example.expenses.model.ClaimStatus;

/** Parsed query string of GET /api/claims. Null fields mean "no filter". */
public record ListQuery(String claimant, ClaimStatus status, Long minTotal, String q, int page, int size) {
}
