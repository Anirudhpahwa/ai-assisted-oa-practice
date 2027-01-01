package com.example.expenses.service;

import com.example.expenses.common.ApiException;
import com.example.expenses.dto.ListQuery;
import com.example.expenses.dto.Requests.AddLine;
import com.example.expenses.dto.Requests.CreateClaim;
import com.example.expenses.dto.Requests.Decide;
import com.example.expenses.model.Category;
import com.example.expenses.model.ClaimStatus;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Component;

@Component
public class ClaimValidator {

    /** A line that passed every check that does not need the database. */
    public record ValidLine(Category category, String description, long amountCents, LocalDate spentOn,
                            String receiptNo) {
    }

    /** A decision request that passed validation. */
    public record ValidDecision(boolean approve, String note) {
    }

    private static ApiException bad(String message) {
        return new ApiException(400, message);
    }

    public String title(CreateClaim request) {
        String title = request.title() == null ? "" : request.title().trim();
        if (title.length() < 3 || title.length() > 80) {
            throw bad("title must be 3 to 80 characters");
        }
        return title;
    }

    public ValidLine line(AddLine request, LocalDate today) {
        Category category = blank(request.category()) ? null : Category.parse(request.category()).orElse(null);
        if (category == null) {
            throw bad("category must be MEAL, TRAVEL, LODGING or OTHER");
        }
        String description = request.description() == null ? "" : request.description().trim();
        if (description.isEmpty() || description.length() > 80) {
            throw bad("description must be 1 to 80 characters");
        }
        Long amount = request.amountCents();
        if (amount == null || amount < 1) {
            throw bad("amountCents must be a whole number of 1 or more");
        }
        if (amount > category.getCapCents()) {
            throw bad("amountCents must not exceed " + category.getCapCents() + " for " + category.name());
        }
        LocalDate spentOn = date(request.spentOn());
        if (spentOn.isAfter(today)) {
            throw bad("spentOn must not be in the future");
        }
        String receipt = request.receiptNo() == null ? "" : request.receiptNo().trim();
        if (receipt.length() > 40) {
            throw bad("receiptNo must be at most 40 characters");
        }
        return new ValidLine(category, description, amount, spentOn, receipt.isEmpty() ? null : receipt);
    }

    public ValidDecision decision(Decide request) {
        String word = request.decision() == null ? "" : request.decision().trim();
        boolean approve = word.equalsIgnoreCase("APPROVE");
        if (!approve && !word.equalsIgnoreCase("REJECT")) {
            throw bad("decision must be APPROVE or REJECT");
        }
        String note = request.note() == null ? "" : request.note().trim();
        if (!approve && note.isEmpty()) {
            throw bad("note is required when rejecting");
        }
        return new ValidDecision(approve, note.isEmpty() ? null : note);
    }

    public ListQuery list(String claimant, String status, String minTotal, String q, String page, String size) {
        String owner = blank(claimant) ? null : claimant.trim();
        ClaimStatus wanted = blank(status) ? null : ClaimStatus.parse(status).orElseThrow(
                () -> bad("status must be DRAFT, SUBMITTED, APPROVED, REJECTED or PAID"));
        Long min = blank(minTotal) ? null : whole(minTotal, "minTotal must be a whole number of 0 or more");
        String text = blank(q) ? null : q.trim();
        int pageNumber = number(page, 0, 0, Integer.MAX_VALUE, "page must be zero or a positive integer");
        int pageSize = number(size, 20, 1, 100, "size must be an integer from 1 to 100");
        return new ListQuery(owner, wanted, min, text, pageNumber, pageSize);
    }

    public YearMonth month(String raw) {
        if (blank(raw) || !raw.trim().matches("\\d{4}-(0[1-9]|1[0-2])")) {
            throw bad("month must be formatted YYYY-MM");
        }
        return YearMonth.parse(raw.trim());
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static LocalDate date(String raw) {
        try {
            if (blank(raw)) {
                throw bad("spentOn must be a date formatted YYYY-MM-DD");
            }
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw bad("spentOn must be a date formatted YYYY-MM-DD");
        }
    }

    private static Long whole(String raw, String message) {
        if (!raw.trim().matches("\\d{1,18}")) {
            throw bad(message);
        }
        return Long.parseLong(raw.trim());
    }

    private static int number(String raw, int fallback, int min, int max, String message) {
        if (blank(raw)) {
            return fallback;
        }
        if (!raw.trim().matches("\\d{1,9}")) {
            throw bad(message);
        }
        int value = Integer.parseInt(raw.trim());
        if (value < min || value > max) {
            throw bad(message);
        }
        return value;
    }
}
