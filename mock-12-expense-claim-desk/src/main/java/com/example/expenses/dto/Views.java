package com.example.expenses.dto;

import com.example.expenses.model.Claim;
import com.example.expenses.model.ClaimLine;
import java.time.Instant;
import java.util.List;

public final class Views {

    private Views() {
    }

    public record LineView(Long id, String category, String description, long amountCents, String spentOn,
                           String receiptNo) {

        public static LineView of(ClaimLine line) {
            return new LineView(line.getId(), line.getCategory().name(), line.getDescription(),
                    line.getAmountCents(), line.getSpentOn().toString(), line.getReceiptNo());
        }
    }

    public record ClaimView(Long id, String claimant, String title, String status, long totalCents,
                            List<LineView> lines, Instant submittedAt, String decidedBy, Instant decidedAt,
                            String decisionNote, Instant paidAt, Instant createdAt) {

        public static ClaimView of(Claim claim, List<ClaimLine> lines) {
            return new ClaimView(claim.getId(), claim.getClaimant(), claim.getTitle(),
                    claim.getStatus().name(), claim.getTotalCents(),
                    lines.stream().map(LineView::of).toList(), claim.getSubmittedAt(),
                    claim.getDecidedBy(), claim.getDecidedAt(), claim.getDecisionNote(),
                    claim.getPaidAt(), claim.getCreatedAt());
        }
    }

    public record PageView<T>(List<T> items, int page, int size, long totalElements, int totalPages) {
    }

    public record CategoryTotal(String category, int lineCount, long totalCents) {
    }

    public record SpendingReport(String month, int claimCount, long grandTotalCents,
                                 List<CategoryTotal> categories) {
    }
}
