package com.example.expenses.service;

import com.example.expenses.common.Actor;
import com.example.expenses.common.ApiException;
import com.example.expenses.dto.Views.CategoryTotal;
import com.example.expenses.dto.Views.SpendingReport;
import com.example.expenses.model.Category;
import com.example.expenses.model.ClaimLine;
import com.example.expenses.model.ClaimStatus;
import com.example.expenses.model.Role;
import com.example.expenses.repo.LineRepository;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private final LineRepository lines;
    private final ClaimValidator validator;

    public ReportService(LineRepository lines, ClaimValidator validator) {
        this.lines = lines;
        this.validator = validator;
    }

    /** Spending per category for one month. */
    @Transactional(readOnly = true)
    public SpendingReport monthly(Actor actor, String rawMonth) {
        if (actor.role() == Role.EMPLOYEE) {
            throw new ApiException(403, "only managers and finance can read reports");
        }
        YearMonth month = validator.month(rawMonth);
        List<ClaimLine> found = lines.findForReport(
                List.of(ClaimStatus.SUBMITTED, ClaimStatus.APPROVED, ClaimStatus.PAID),
                month.atDay(1), month.plusMonths(1).atDay(1));
        List<CategoryTotal> categories = new ArrayList<>();
        long grandTotal = 0;
        for (Category category : Category.values()) {
            int count = 0;
            long total = 0;
            for (ClaimLine line : found) {
                if (line.getCategory() == category) {
                    count++;
                    total += line.getAmountCents();
                }
            }
            categories.add(new CategoryTotal(category.name(), count, total));
            grandTotal += total;
        }
        Set<Long> claimIds = new HashSet<>();
        for (ClaimLine line : found) {
            claimIds.add(line.getClaimId());
        }
        return new SpendingReport(month.toString(), claimIds.size(), grandTotal, categories);
    }
}
