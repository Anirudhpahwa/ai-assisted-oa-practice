package com.example.expenses.web;

import com.example.expenses.common.Actor;
import com.example.expenses.dto.Views.SpendingReport;
import com.example.expenses.service.ReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private static final String USER = "X-User";
    private static final String ROLE = "X-Role";

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/spending")
    public SpendingReport spending(
            @RequestHeader(value = USER, required = false) String user,
            @RequestHeader(value = ROLE, required = false) String role,
            @RequestParam(name = "month", required = false) String month) {
        return reports.monthly(Actor.from(user, role), month);
    }
}
