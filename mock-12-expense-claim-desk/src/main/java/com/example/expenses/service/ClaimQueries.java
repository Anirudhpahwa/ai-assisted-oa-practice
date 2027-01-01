package com.example.expenses.service;

import com.example.expenses.common.Actor;
import com.example.expenses.dto.ListQuery;
import com.example.expenses.model.Claim;
import com.example.expenses.model.Role;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

public final class ClaimQueries {

    private ClaimQueries() {
    }

    /** Builds the filter for one list request. All conditions apply together. */
    public static Specification<Claim> matching(Actor actor, ListQuery query) {
        String owner = query.claimant() != null ? query.claimant()
                : actor.role() == Role.EMPLOYEE ? actor.user() : null;
        return (root, cq, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (owner != null) {
                all.add(cb.equal(root.get("claimant"), owner));
            }
            if (query.status() != null) {
                all.add(cb.equal(root.get("status"), query.status()));
            }
            if (query.minTotal() != null) {
                all.add(cb.greaterThanOrEqualTo(root.get("totalCents"), query.minTotal()));
            }
            if (query.q() != null) {
                all.add(cb.like(cb.lower(root.get("title")), "%" + query.q().toLowerCase() + "%"));
            }
            return cb.and(all.toArray(new Predicate[0]));
        };
    }

    /** Newest claims first; claims created at the same moment, highest id first. */
    public static PageRequest pageRequest(ListQuery query) {
        Sort sort = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        return PageRequest.of(query.page(), query.size(), sort);
    }
}
