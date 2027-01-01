package com.example.expenses.service;

import com.example.expenses.common.Actor;
import com.example.expenses.common.ApiException;
import com.example.expenses.dto.Requests.Decide;
import com.example.expenses.model.Claim;
import com.example.expenses.model.ClaimStatus;
import com.example.expenses.model.Role;
import com.example.expenses.repo.LineRepository;
import com.example.expenses.service.ClaimValidator.ValidDecision;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The steps a claim goes through after it has been drafted. */
@Service
public class ClaimWorkflow {

    private final ClaimService claims;
    private final LineRepository lines;
    private final ClaimValidator validator;
    private final DecisionPolicy policy;
    private final Clock clock;

    public ClaimWorkflow(ClaimService claims, LineRepository lines, ClaimValidator validator,
                         DecisionPolicy policy, Clock clock) {
        this.claims = claims;
        this.lines = lines;
        this.validator = validator;
        this.policy = policy;
        this.clock = clock;
    }

    @Transactional
    public Claim submit(Long id, Actor actor) {
        Claim claim = claims.requireDraftOf(id, actor);
        if (lines.countByClaimId(claim.getId()) == 0) {
            throw new ApiException(409, "claim has no lines");
        }
        claim.setStatus(ClaimStatus.SUBMITTED);
        claim.setSubmittedAt(clock.instant());
        return claim;
    }

    @Transactional
    public Claim decide(Long id, Actor actor, Decide request) {
        Claim claim = claims.require(id);
        if (actor.role() == Role.EMPLOYEE) {
            throw new ApiException(403, "only managers and finance can decide");
        }
        ValidDecision decision = validator.decision(request);
        if (actor.user().equals(claim.getClaimant())) {
            throw new ApiException(403, "you cannot decide your own claim");
        }
        if (claim.getStatus() != ClaimStatus.SUBMITTED) {
            throw new ApiException(409, "claim is not submitted");
        }
        if (decision.approve() && !policy.canApprove(actor.role(), claim.getTotalCents())) {
            throw new ApiException(403, "amount above your approval limit");
        }
        claim.setStatus(decision.approve() ? ClaimStatus.APPROVED : ClaimStatus.REJECTED);
        claim.setDecidedBy(actor.user());
        claim.setDecidedAt(clock.instant());
        claim.setDecisionNote(decision.note());
        return claim;
    }

    @Transactional
    public Claim pay(Long id, Actor actor) {
        Claim claim = claims.require(id);
        if (actor.role() != Role.FINANCE) {
            throw new ApiException(403, "only finance can mark a claim paid");
        }
        if (claim.getStatus() != ClaimStatus.APPROVED) {
            throw new ApiException(409, "claim is not approved");
        }
        Instant now = clock.instant();
        claim.setStatus(ClaimStatus.PAID);
        claim.setDecidedAt(now);
        return claim;
    }
}
