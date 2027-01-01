package com.example.expenses.service;

import com.example.expenses.model.Role;
import org.springframework.stereotype.Component;

/** Who may approve how much. */
@Component
public class DecisionPolicy {

    static final long MANAGER_LIMIT_CENTS = 100_000;

    public boolean canApprove(Role role, long totalCents) {
        if (role == Role.FINANCE) {
            return true;
        }
        return totalCents < MANAGER_LIMIT_CENTS;
    }
}
