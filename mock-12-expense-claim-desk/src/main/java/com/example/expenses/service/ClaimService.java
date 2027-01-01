package com.example.expenses.service;

import com.example.expenses.common.Actor;
import com.example.expenses.common.ApiException;
import com.example.expenses.dto.ListQuery;
import com.example.expenses.dto.Requests.AddLine;
import com.example.expenses.dto.Requests.CreateClaim;
import com.example.expenses.dto.Views.ClaimView;
import com.example.expenses.dto.Views.PageView;
import com.example.expenses.model.Claim;
import com.example.expenses.model.ClaimLine;
import com.example.expenses.model.ClaimStatus;
import com.example.expenses.model.Role;
import com.example.expenses.repo.ClaimRepository;
import com.example.expenses.repo.LineRepository;
import com.example.expenses.service.ClaimValidator.ValidLine;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimService {

    private final ClaimRepository claims;
    private final LineRepository lines;
    private final ClaimValidator validator;
    private final Clock clock;

    public ClaimService(ClaimRepository claims, LineRepository lines, ClaimValidator validator, Clock clock) {
        this.claims = claims;
        this.lines = lines;
        this.validator = validator;
        this.clock = clock;
    }

    public Claim require(Long id) {
        return claims.findById(id).orElseThrow(() -> new ApiException(404, "claim not found"));
    }

    /** The claim, if the actor may change it: only its claimant, and only while it is a draft. */
    public Claim requireDraftOf(Long id, Actor actor) {
        Claim claim = requireOwnedBy(id, actor);
        if (claim.getStatus() != ClaimStatus.DRAFT) {
            throw new ApiException(409, "claim is not a draft");
        }
        return claim;
    }

    public Claim requireOwnedBy(Long id, Actor actor) {
        Claim claim = require(id);
        if (!actor.user().equals(claim.getClaimant())) {
            throw new ApiException(403, "only the claimant can change this claim");
        }
        return claim;
    }

    public ClaimView view(Claim claim) {
        return ClaimView.of(claim, lines.findByClaimIdOrderByIdAsc(claim.getId()));
    }

    @Transactional
    public ClaimView create(Actor actor, CreateClaim request) {
        Claim claim = new Claim();
        claim.setClaimant(actor.user());
        claim.setTitle(validator.title(request));
        claim.setStatus(ClaimStatus.DRAFT);
        claim.setTotalCents(0);
        claim.setCreatedAt(clock.instant());
        return view(claims.save(claim));
    }

    @Transactional(readOnly = true)
    public ClaimView show(Long id, Actor actor) {
        Claim claim = require(id);
        boolean mayView = actor.user().equals(claim.getClaimant()) || actor.role() == Role.MANAGER;
        if (!mayView) {
            throw new ApiException(403, "not allowed to view this claim");
        }
        return view(claim);
    }

    @Transactional(readOnly = true)
    public PageView<ClaimView> list(Actor actor, ListQuery query) {
        Page<Claim> page = claims.findAll(ClaimQueries.matching(actor, query), ClaimQueries.pageRequest(query));
        List<ClaimView> items = page.getContent().stream().map(this::view).toList();
        return new PageView<>(items, query.page(), query.size(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional
    public ClaimView addLine(Long id, Actor actor, AddLine request) {
        Claim claim = requireDraftOf(id, actor);
        ValidLine valid = validator.line(request, LocalDate.now(clock));
        if (valid.receiptNo() != null
                && lines.receiptUsed(actor.user(), valid.receiptNo(), ClaimStatus.REJECTED)) {
            throw new ApiException(409, "receipt already claimed");
        }
        ClaimLine line = new ClaimLine();
        line.setClaimId(claim.getId());
        line.setCategory(valid.category());
        line.setDescription(valid.description());
        line.setAmountCents(valid.amountCents());
        line.setSpentOn(valid.spentOn());
        line.setReceiptNo(valid.receiptNo());
        lines.save(line);
        recalculate(claim);
        return view(claim);
    }

    @Transactional
    public ClaimView removeLine(Long id, Long lineId, Actor actor) {
        Claim claim = requireDraftOf(id, actor);
        ClaimLine line = lines.findById(lineId).orElseThrow(() -> new ApiException(404, "line not found"));
        lines.delete(line);
        return view(claim);
    }

    private void recalculate(Claim claim) {
        long total = lines.findByClaimIdOrderByIdAsc(claim.getId()).stream()
                .mapToLong(ClaimLine::getAmountCents).sum();
        claim.setTotalCents(total);
    }
}
