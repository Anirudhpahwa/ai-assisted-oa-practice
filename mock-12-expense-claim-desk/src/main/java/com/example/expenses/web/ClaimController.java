package com.example.expenses.web;

import com.example.expenses.common.Actor;
import com.example.expenses.dto.ListQuery;
import com.example.expenses.dto.Requests.AddLine;
import com.example.expenses.dto.Requests.CreateClaim;
import com.example.expenses.dto.Requests.Decide;
import com.example.expenses.dto.Views.ClaimView;
import com.example.expenses.dto.Views.PageView;
import com.example.expenses.service.ClaimService;
import com.example.expenses.service.ClaimValidator;
import com.example.expenses.service.ClaimWorkflow;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/claims")
public class ClaimController {

    private static final String USER = "X-User";
    private static final String ROLE = "X-Role";

    private final ClaimService service;
    private final ClaimWorkflow workflow;
    private final ClaimValidator validator;

    public ClaimController(ClaimService service, ClaimWorkflow workflow, ClaimValidator validator) {
        this.service = service;
        this.workflow = workflow;
        this.validator = validator;
    }

    @PostMapping
    public ResponseEntity<ClaimView> create(
            @RequestHeader(value = USER, required = false) String user,
            @RequestHeader(value = ROLE, required = false) String role,
            @RequestBody(required = false) CreateClaim body) {
        Actor actor = Actor.from(user, role);
        CreateClaim request = body == null ? new CreateClaim(null) : body;
        return ResponseEntity.status(201).body(service.create(actor, request));
    }

    @GetMapping
    public PageView<ClaimView> list(
            @RequestHeader(value = USER, required = false) String user,
            @RequestHeader(value = ROLE, required = false) String role,
            @RequestParam(name = "claimant", required = false) String claimant,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "min", required = false) String minTotal,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "size", required = false) String size) {
        Actor actor = Actor.from(user, role);
        ListQuery query = validator.list(claimant, status, minTotal, q, page, size);
        return service.list(actor, query);
    }

    @GetMapping("/{id}")
    public ClaimView show(
            @RequestHeader(value = USER, required = false) String user,
            @RequestHeader(value = ROLE, required = false) String role,
            @PathVariable Long id) {
        return service.show(id, Actor.from(user, role));
    }

    @PostMapping("/{id}/lines")
    public ResponseEntity<ClaimView> addLine(
            @RequestHeader(value = USER, required = false) String user,
            @RequestHeader(value = ROLE, required = false) String role,
            @PathVariable Long id,
            @RequestBody(required = false) AddLine body) {
        Actor actor = Actor.from(user, role);
        AddLine request = body == null ? new AddLine(null, null, null, null, null) : body;
        return ResponseEntity.status(201).body(service.addLine(id, actor, request));
    }

    @DeleteMapping("/{id}/lines/{lineId}")
    public ClaimView removeLine(
            @RequestHeader(value = USER, required = false) String user,
            @RequestHeader(value = ROLE, required = false) String role,
            @PathVariable Long id,
            @PathVariable Long lineId) {
        return service.removeLine(id, lineId, Actor.from(user, role));
    }

    @PostMapping("/{id}/submit")
    public ClaimView submit(
            @RequestHeader(value = USER, required = false) String user,
            @RequestHeader(value = ROLE, required = false) String role,
            @PathVariable Long id) {
        return service.view(workflow.submit(id, Actor.from(user, role)));
    }

    @PostMapping("/{id}/decision")
    public ClaimView decide(
            @RequestHeader(value = USER, required = false) String user,
            @RequestHeader(value = ROLE, required = false) String role,
            @PathVariable Long id,
            @RequestBody(required = false) Decide body) {
        Actor actor = Actor.from(user, role);
        Decide request = body == null ? new Decide(null, null) : body;
        return service.view(workflow.decide(id, actor, request));
    }

    @PostMapping("/{id}/pay")
    public ClaimView pay(
            @RequestHeader(value = USER, required = false) String user,
            @RequestHeader(value = ROLE, required = false) String role,
            @PathVariable Long id) {
        return service.view(workflow.pay(id, Actor.from(user, role)));
    }
}
