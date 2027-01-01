package com.example.expenses;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.example.expenses.model.Category;
import com.example.expenses.model.Claim;
import com.example.expenses.model.ClaimLine;
import com.example.expenses.model.ClaimStatus;
import com.example.expenses.repo.ClaimRepository;
import com.example.expenses.repo.LineRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class ClaimApiTest {

    /** The moment the application believes it is during every test. */
    static final Instant NOW = Instant.parse("2027-03-01T12:00:00Z");

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ClaimRepository claims;
    @Autowired LineRepository lines;

    record Resp(int status, JsonNode body) {
        String text(String field) {
            return body.get(field).asText();
        }

        long number(String field) {
            return body.get(field).asLong();
        }
    }

    @BeforeEach
    void clean() {
        lines.deleteAll();
        claims.deleteAll();
    }

    Resp call(String method, String path, String user, String role, Object body) throws Exception {
        MockHttpServletRequestBuilder req = request(HttpMethod.valueOf(method), path);
        if (user != null) {
            req.header("X-User", user);
        }
        if (role != null) {
            req.header("X-Role", role);
        }
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        MvcResult result = mvc.perform(req).andReturn();
        String text = result.getResponse().getContentAsString();
        return new Resp(result.getResponse().getStatus(), text.isEmpty() ? NullNode.getInstance() : json.readTree(text));
    }

    Resp get(String path, String user, String role) throws Exception {
        return call("GET", path, user, role, null);
    }

    Map<String, Object> line(String category, String description, Long amount, String spentOn, String receipt) {
        Map<String, Object> body = new HashMap<>();
        body.put("category", category);
        body.put("description", description);
        body.put("amountCents", amount);
        body.put("spentOn", spentOn);
        body.put("receiptNo", receipt);
        return body;
    }

    Map<String, Object> decision(String decision, String note) {
        Map<String, Object> body = new HashMap<>();
        body.put("decision", decision);
        body.put("note", note);
        return body;
    }

    Claim seed(String claimant, String title, ClaimStatus status, long total, String createdAt) {
        Claim claim = new Claim();
        claim.setClaimant(claimant);
        claim.setTitle(title);
        claim.setStatus(status);
        claim.setTotalCents(total);
        claim.setCreatedAt(Instant.parse(createdAt));
        return claims.save(claim);
    }

    Claim seed(String claimant, String title, ClaimStatus status, long total) {
        return seed(claimant, title, status, total, "2027-02-20T09:00:00Z");
    }

    ClaimLine seedLine(Claim claim, Category category, long amount, String spentOn, String receipt) {
        ClaimLine line = new ClaimLine();
        line.setClaimId(claim.getId());
        line.setCategory(category);
        line.setDescription("Expense");
        line.setAmountCents(amount);
        line.setSpentOn(LocalDate.parse(spentOn));
        line.setReceiptNo(receipt);
        return lines.save(line);
    }

    List<String> titles(Resp response) {
        List<String> titles = new ArrayList<>();
        for (JsonNode item : response.body().get("items")) {
            titles.add(item.get("title").asText());
        }
        return titles;
    }

    @Test
    void createClaim() throws Exception {
        Resp r = call("POST", "/api/claims", null, null, Map.of("title", "Berlin trip"));
        assertEquals(401, r.status());
        assertEquals("X-User header required", r.text("error"));
        r = call("POST", "/api/claims", "ana", "ADMIN", Map.of("title", "Berlin trip"));
        assertEquals(400, r.status());
        assertEquals("role must be EMPLOYEE, MANAGER or FINANCE", r.text("error"));
        for (String title : new String[] {" ab ", "   ", "x".repeat(81)}) {
            r = call("POST", "/api/claims", "ana", null, Map.of("title", title));
            assertEquals(400, r.status());
            assertEquals("title must be 3 to 80 characters", r.text("error"));
        }
        r = call("POST", "/api/claims", "ana", null, null);
        assertEquals(400, r.status());
        assertEquals("title must be 3 to 80 characters", r.text("error"));

        r = call("POST", "/api/claims", " ana ", null, Map.of("title", " Berlin trip "));
        assertEquals(201, r.status());
        assertEquals("Berlin trip", r.text("title"));
        assertEquals("ana", r.text("claimant"));
        assertEquals("DRAFT", r.text("status"));
        assertEquals(0L, r.number("totalCents"));
        assertEquals(0, r.body().get("lines").size());
        assertEquals(NullNode.getInstance(), r.body().get("submittedAt"));
        assertEquals(NullNode.getInstance(), r.body().get("decidedBy"));
        assertEquals(NullNode.getInstance(), r.body().get("paidAt"));
        assertEquals("2027-03-01T12:00:00Z", r.text("createdAt"));
        long id = r.number("id");

        r = get("/api/claims/" + id, "ana", null);
        assertEquals(200, r.status());
        assertEquals("Berlin trip", r.text("title"));
        r = get("/api/claims/" + id, "bob", null);
        assertEquals(403, r.status());
        assertEquals("not allowed to view this claim", r.text("error"));
        r = get("/api/claims/" + id, "mia", " manager ");
        assertEquals(200, r.status());
        r = get("/api/claims/" + id, "fay", "finance");
        assertEquals(200, r.status());
        assertEquals("Berlin trip", r.text("title"));
        r = get("/api/claims/999999", "ana", null);
        assertEquals(404, r.status());
        assertEquals("claim not found", r.text("error"));
        r = get("/api/claims/abc", "ana", null);
        assertEquals(404, r.status());
        assertEquals("not found", r.text("error"));
    }

    @Test
    void manageLines() throws Exception {
        long claimId = call("POST", "/api/claims", "ana", null, Map.of("title", "Berlin trip")).number("id");
        long otherId = call("POST", "/api/claims", "ana", null, Map.of("title", "Paris trip")).number("id");
        String path = "/api/claims/" + claimId + "/lines";

        Resp r = call("POST", path, "bob", null, line("MEAL", "Lunch", 2500L, "2027-02-26", "R-100"));
        assertEquals(403, r.status());
        assertEquals("only the claimant can change this claim", r.text("error"));
        r = call("POST", "/api/claims/999999/lines", "ana", null, line("MEAL", "Lunch", 2500L, "2027-02-26", null));
        assertEquals(404, r.status());
        assertEquals("claim not found", r.text("error"));

        Object[][] invalid = {
            {line("FOOD", "Lunch", 2500L, "2027-02-26", null), "category must be MEAL, TRAVEL, LODGING or OTHER"},
            {line(null, "Lunch", 2500L, "2027-02-26", null), "category must be MEAL, TRAVEL, LODGING or OTHER"},
            {line("MEAL", "   ", 2500L, "2027-02-26", null), "description must be 1 to 80 characters"},
            {line("MEAL", "Lunch", 0L, "2027-02-26", null), "amountCents must be a whole number of 1 or more"},
            {line("MEAL", "Lunch", null, "2027-02-26", null), "amountCents must be a whole number of 1 or more"},
            {line("MEAL", "Lunch", 7501L, "2027-02-26", null), "amountCents must not exceed 7500 for MEAL"},
            {line("TRAVEL", "Train", 50001L, "2027-02-26", null), "amountCents must not exceed 50000 for TRAVEL"},
            {line("MEAL", "Lunch", 2500L, "2027-3-1", null), "spentOn must be a date formatted YYYY-MM-DD"},
            {line("MEAL", "Lunch", 2500L, "2027-02-30", null), "spentOn must be a date formatted YYYY-MM-DD"},
            {line("MEAL", "Lunch", 2500L, "2027-03-02", null), "spentOn must not be in the future"},
            {line("MEAL", "Lunch", 2500L, "2027-02-26", "r".repeat(41)), "receiptNo must be at most 40 characters"},
        };
        for (Object[] bad : invalid) {
            r = call("POST", path, "ana", null, bad[0]);
            assertEquals(400, r.status());
            assertEquals(bad[1], r.text("error"));
        }

        r = call("POST", path, "ana", null, line(" meal ", " Lunch ", 2500L, "2027-02-26", " R-100 "));
        assertEquals(201, r.status());
        assertEquals(2500L, r.number("totalCents"));
        assertEquals("MEAL", r.body().get("lines").get(0).get("category").asText());
        assertEquals("Lunch", r.body().get("lines").get(0).get("description").asText());
        assertEquals("R-100", r.body().get("lines").get(0).get("receiptNo").asText());
        assertEquals("2027-02-26", r.body().get("lines").get(0).get("spentOn").asText());
        r = call("POST", path, "ana", null, line("TRAVEL", "Train to Berlin", 18000L, "2027-02-27", "T-200"));
        assertEquals(201, r.status());
        r = call("POST", path, "ana", null, line("MEAL", "Dinner", 7500L, "2027-03-01", "  "));
        assertEquals(201, r.status());
        assertEquals(28000L, r.number("totalCents"));
        assertEquals(3, r.body().get("lines").size());
        assertEquals(NullNode.getInstance(), r.body().get("lines").get(2).get("receiptNo"));
        r = call("POST", path, "ana", null, line("OTHER", "Parking", 1000L, "2027-03-01", ""));
        assertEquals(201, r.status());
        assertEquals(29000L, r.number("totalCents"));

        r = call("POST", path, "ana", null, line("MEAL", "Snack", 100L, "2027-02-26", "r-100"));
        assertEquals(409, r.status());
        assertEquals("receipt already claimed", r.text("error"));
        r = call("POST", "/api/claims/" + otherId + "/lines", "ana", null, line("MEAL", "Snack", 100L, "2027-02-26", "t-200"));
        assertEquals(409, r.status());
        assertEquals("receipt already claimed", r.text("error"));
        assertEquals(29000L, get("/api/claims/" + claimId, "ana", null).number("totalCents"));

        long bobClaim = call("POST", "/api/claims", "bob", null, Map.of("title", "Bob trip")).number("id");
        r = call("POST", "/api/claims/" + bobClaim + "/lines", "bob", null, line("MEAL", "Lunch", 900L, "2027-02-26", "R-100"));
        assertEquals(201, r.status());
        Claim rejected = seed("ana", "Old claim", ClaimStatus.REJECTED, 500L);
        seedLine(rejected, Category.OTHER, 500L, "2027-01-10", "X-9");
        r = call("POST", "/api/claims/" + otherId + "/lines", "ana", null, line("OTHER", "Taxi", 500L, "2027-02-01", "x-9"));
        assertEquals(201, r.status());

        long paris = call("POST", "/api/claims/" + otherId + "/lines", "ana", null,
                line("MEAL", "Coffee", 1000L, "2027-02-02", null)).body().get("lines").get(1).get("id").asLong();
        r = call("DELETE", path + "/" + paris, "ana", null, null);
        assertEquals(404, r.status());
        assertEquals("line not found", r.text("error"));
        assertEquals(2, get("/api/claims/" + otherId, "ana", null).body().get("lines").size());

        long dinner = get("/api/claims/" + claimId, "ana", null).body().get("lines").get(2).get("id").asLong();
        r = call("DELETE", path + "/" + dinner, "bob", null, null);
        assertEquals(403, r.status());
        r = call("DELETE", path + "/" + dinner, "ana", null, null);
        assertEquals(200, r.status());
        assertEquals(21500L, r.number("totalCents"));
        assertEquals(3, r.body().get("lines").size());
        assertEquals(21500L, get("/api/claims/" + claimId, "ana", null).number("totalCents"));
        r = call("DELETE", path + "/" + dinner, "ana", null, null);
        assertEquals(404, r.status());
        assertEquals("line not found", r.text("error"));

        r = call("POST", "/api/claims/" + claimId + "/submit", "ana", null, null);
        assertEquals(200, r.status());
        r = call("POST", path, "ana", null, line("MEAL", "Snack", 100L, "2027-02-26", null));
        assertEquals(409, r.status());
        assertEquals("claim is not a draft", r.text("error"));
        long first = lines.findByClaimIdOrderByIdAsc(claimId).get(0).getId();
        r = call("DELETE", path + "/" + first, "ana", null, null);
        assertEquals(409, r.status());
        assertEquals("claim is not a draft", r.text("error"));
    }

    @Test
    void submitAndPay() throws Exception {
        Claim empty = seed("ana", "Empty claim", ClaimStatus.DRAFT, 0);
        Resp r = call("POST", "/api/claims/" + empty.getId() + "/submit", "bob", null, null);
        assertEquals(403, r.status());
        assertEquals("only the claimant can change this claim", r.text("error"));
        r = call("POST", "/api/claims/" + empty.getId() + "/submit", "ana", null, null);
        assertEquals(409, r.status());
        assertEquals("claim has no lines", r.text("error"));
        r = call("POST", "/api/claims/999999/submit", "ana", null, null);
        assertEquals(404, r.status());

        seedLine(empty, Category.MEAL, 2000L, "2027-02-26", null);
        r = call("POST", "/api/claims/" + empty.getId() + "/submit", "ana", null, null);
        assertEquals(200, r.status());
        assertEquals("SUBMITTED", r.text("status"));
        assertEquals("2027-03-01T12:00:00Z", r.text("submittedAt"));
        r = call("POST", "/api/claims/" + empty.getId() + "/submit", "ana", null, null);
        assertEquals(409, r.status());
        assertEquals("claim is not a draft", r.text("error"));

        Claim approved = seed("ana", "Approved claim", ClaimStatus.APPROVED, 5000);
        approved.setDecidedBy("mia");
        approved.setDecidedAt(Instant.parse("2027-02-28T10:00:00Z"));
        claims.save(approved);
        String pay = "/api/claims/" + approved.getId() + "/pay";
        r = call("POST", pay, "ana", null, null);
        assertEquals(403, r.status());
        assertEquals("only finance can mark a claim paid", r.text("error"));
        r = call("POST", pay, "mia", "MANAGER", null);
        assertEquals(403, r.status());
        r = call("POST", "/api/claims/" + empty.getId() + "/pay", "fay", "FINANCE", null);
        assertEquals(409, r.status());
        assertEquals("claim is not approved", r.text("error"));
        r = call("POST", "/api/claims/999999/pay", "fay", "FINANCE", null);
        assertEquals(404, r.status());

        r = call("POST", pay, "fay", "FINANCE", null);
        assertEquals(200, r.status());
        assertEquals("PAID", r.text("status"));
        assertEquals("2027-03-01T12:00:00Z", r.text("paidAt"));
        assertEquals("2027-02-28T10:00:00Z", r.text("decidedAt"));
        assertEquals("mia", r.text("decidedBy"));
        r = call("POST", pay, "fay", "FINANCE", null);
        assertEquals(409, r.status());
        assertEquals("claim is not approved", r.text("error"));
    }

    @Test
    void decideClaim() throws Exception {
        Claim small = seed("ana", "Small claim", ClaimStatus.SUBMITTED, 40000);
        String path = "/api/claims/" + small.getId() + "/decision";

        Resp r = call("POST", "/api/claims/999999/decision", "mia", "MANAGER", decision("APPROVE", null));
        assertEquals(404, r.status());
        r = call("POST", path, "bob", null, decision("APPROVE", null));
        assertEquals(403, r.status());
        assertEquals("only managers and finance can decide", r.text("error"));
        for (Object body : new Object[] {decision("MAYBE", null), decision(null, null), null}) {
            r = call("POST", path, "mia", "MANAGER", body);
            assertEquals(400, r.status());
            assertEquals("decision must be APPROVE or REJECT", r.text("error"));
        }
        for (String note : new String[] {null, "", "   "}) {
            r = call("POST", path, "mia", "MANAGER", decision("REJECT", note));
            assertEquals(400, r.status());
            assertEquals("note is required when rejecting", r.text("error"));
        }
        Claim own = seed("mia", "Mia claim", ClaimStatus.SUBMITTED, 1000);
        r = call("POST", "/api/claims/" + own.getId() + "/decision", "mia", "MANAGER", decision("APPROVE", null));
        assertEquals(403, r.status());
        assertEquals("you cannot decide your own claim", r.text("error"));
        Claim draft = seed("ana", "Draft claim", ClaimStatus.DRAFT, 1000);
        r = call("POST", "/api/claims/" + draft.getId() + "/decision", "mia", "MANAGER", decision("APPROVE", null));
        assertEquals(409, r.status());
        assertEquals("claim is not submitted", r.text("error"));

        Claim edge = seed("ana", "Exactly the limit", ClaimStatus.SUBMITTED, 100000);
        Claim large = seed("ana", "Above the limit", ClaimStatus.SUBMITTED, 100001);
        r = call("POST", "/api/claims/" + large.getId() + "/decision", "mia", "MANAGER", decision("approve", null));
        assertEquals(403, r.status());
        assertEquals("amount above your approval limit", r.text("error"));
        assertEquals(ClaimStatus.SUBMITTED, claims.findById(large.getId()).orElseThrow().getStatus());
        r = call("POST", "/api/claims/" + edge.getId() + "/decision", "mia", "MANAGER", decision("APPROVE", null));
        assertEquals(200, r.status());
        assertEquals("APPROVED", r.text("status"));

        r = call("POST", path, "mia", "MANAGER", decision(" approve ", " looks fine "));
        assertEquals(200, r.status());
        assertEquals("APPROVED", r.text("status"));
        assertEquals("mia", r.text("decidedBy"));
        assertEquals("2027-03-01T12:00:00Z", r.text("decidedAt"));
        assertEquals("looks fine", r.text("decisionNote"));
        r = call("POST", path, "mia", "MANAGER", decision("APPROVE", null));
        assertEquals(409, r.status());
        assertEquals("claim is not submitted", r.text("error"));

        r = call("POST", "/api/claims/" + large.getId() + "/decision", "fay", "FINANCE", decision("APPROVE", null));
        assertEquals(200, r.status());
        assertEquals("APPROVED", r.text("status"));
        assertEquals("fay", r.text("decidedBy"));
        assertEquals(NullNode.getInstance(), r.body().get("decisionNote"));

        Claim another = seed("cy", "Rejected one", ClaimStatus.SUBMITTED, 250000);
        r = call("POST", "/api/claims/" + another.getId() + "/decision", "mia", "MANAGER", decision("REJECT", " No receipts "));
        assertEquals(200, r.status());
        assertEquals("REJECTED", r.text("status"));
        assertEquals("No receipts", r.text("decisionNote"));
    }

    @Test
    void listClaims() throws Exception {
        Claim c1 = seed("ana", "Berlin trip", ClaimStatus.DRAFT, 5000, "2027-02-20T09:00:00Z");
        Claim c2 = seed("ana", "Berlin workshop", ClaimStatus.SUBMITTED, 25000, "2027-02-21T09:00:00Z");
        Claim c3 = seed("bob", "Paris trip", ClaimStatus.APPROVED, 120000, "2027-02-22T09:00:00Z");
        Claim c4 = seed("ana", "Conference", ClaimStatus.PAID, 80000, "2027-02-23T10:00:00Z");
        Claim c5 = seed("bob", "Office supplies", ClaimStatus.REJECTED, 1500, "2027-02-23T10:00:00Z");
        Claim c6 = seed("cy", "Client dinner", ClaimStatus.SUBMITTED, 9900, "2027-02-24T09:00:00Z");

        Resp r = get("/api/claims", null, null);
        assertEquals(401, r.status());
        r = get("/api/claims", "ana", null);
        assertEquals(200, r.status());
        assertEquals(List.of("Conference", "Berlin workshop", "Berlin trip"), titles(r));
        assertEquals(3L, r.number("totalElements"));
        assertEquals(1, r.body().get("totalPages").asInt());
        assertEquals(0, r.body().get("page").asInt());
        assertEquals(20, r.body().get("size").asInt());
        assertEquals("ana", r.body().get("items").get(0).get("claimant").asText());
        r = get("/api/claims?claimant=bob", "ana", null);
        assertEquals(List.of("Conference", "Berlin workshop", "Berlin trip"), titles(r));
        r = get("/api/claims?status=SUBMITTED", "ana", "EMPLOYEE");
        assertEquals(List.of("Berlin workshop"), titles(r));

        r = get("/api/claims", "mia", "MANAGER");
        assertEquals(List.of("Client dinner", "Office supplies", "Conference", "Paris trip", "Berlin workshop", "Berlin trip"),
                titles(r));
        assertEquals(6L, r.number("totalElements"));
        r = get("/api/claims?claimant=bob", "mia", "manager");
        assertEquals(List.of("Office supplies", "Paris trip"), titles(r));
        r = get("/api/claims?status=submitted", "fay", "FINANCE");
        assertEquals(List.of("Client dinner", "Berlin workshop"), titles(r));
        r = get("/api/claims?q=TRIP", "mia", "MANAGER");
        assertEquals(List.of("Paris trip", "Berlin trip"), titles(r));
        r = get("/api/claims?minTotal=25000", "mia", "MANAGER");
        assertEquals(List.of("Conference", "Paris trip", "Berlin workshop"), titles(r));
        assertEquals(3L, r.number("totalElements"));
        r = get("/api/claims?status=SUBMITTED&minTotal=10000&q=berlin&claimant=ana", "mia", "MANAGER");
        assertEquals(List.of("Berlin workshop"), titles(r));

        r = get("/api/claims?size=2&page=1", "mia", "MANAGER");
        assertEquals(List.of("Conference", "Paris trip"), titles(r));
        assertEquals(6L, r.number("totalElements"));
        assertEquals(3, r.body().get("totalPages").asInt());
        assertEquals(1, r.body().get("page").asInt());
        assertEquals(2, r.body().get("size").asInt());
        r = get("/api/claims?size=4&page=1", "mia", "MANAGER");
        assertEquals(List.of("Berlin workshop", "Berlin trip"), titles(r));
        assertEquals(2, r.body().get("totalPages").asInt());
        r = get("/api/claims?size=2&page=5", "mia", "MANAGER");
        assertEquals(List.of(), titles(r));
        assertEquals(6L, r.number("totalElements"));

        String[][] invalid = {
            {"status=BOGUS", "status must be DRAFT, SUBMITTED, APPROVED, REJECTED or PAID"},
            {"minTotal=-1", "minTotal must be a whole number of 0 or more"},
            {"minTotal=abc", "minTotal must be a whole number of 0 or more"},
            {"page=-1", "page must be zero or a positive integer"},
            {"size=0", "size must be an integer from 1 to 100"},
            {"size=101", "size must be an integer from 1 to 100"},
        };
        for (String[] bad : invalid) {
            r = get("/api/claims?" + bad[0], "mia", "MANAGER");
            assertEquals(400, r.status());
            assertEquals(bad[1], r.text("error"));
        }
    }

    @Test
    void spendingReport() throws Exception {
        Claim a1 = seed("ana", "Approved trip", ClaimStatus.APPROVED, 25000);
        seedLine(a1, Category.MEAL, 3000, "2027-02-10", null);
        seedLine(a1, Category.TRAVEL, 20000, "2027-02-11", null);
        seedLine(a1, Category.MEAL, 2000, "2027-03-01", null);
        Claim p1 = seed("bob", "Paid trip", ClaimStatus.PAID, 19500);
        seedLine(p1, Category.LODGING, 15000, "2027-02-28", null);
        seedLine(p1, Category.MEAL, 4500, "2027-02-15", null);
        Claim s1 = seed("ana", "Waiting", ClaimStatus.SUBMITTED, 7000);
        seedLine(s1, Category.MEAL, 7000, "2027-02-12", null);
        Claim r1 = seed("bob", "Refused", ClaimStatus.REJECTED, 9000);
        seedLine(r1, Category.OTHER, 9000, "2027-02-13", null);
        Claim d1 = seed("ana", "Unsent", ClaimStatus.DRAFT, 5000);
        seedLine(d1, Category.TRAVEL, 5000, "2027-02-14", null);

        Resp r = get("/api/reports/spending?month=2027-02", null, null);
        assertEquals(401, r.status());
        r = get("/api/reports/spending?month=2027-02", "ana", null);
        assertEquals(403, r.status());
        assertEquals("only managers and finance can read reports", r.text("error"));
        for (String month : new String[] {"", "2027-13", "2027-2", "2027", "Feb 2027"}) {
            r = get("/api/reports/spending?month=" + month, "mia", "MANAGER");
            assertEquals(400, r.status());
            assertEquals("month must be formatted YYYY-MM", r.text("error"));
        }
        r = get("/api/reports/spending", "mia", "MANAGER");
        assertEquals(400, r.status());

        r = get("/api/reports/spending?month=2027-02", "mia", "MANAGER");
        assertEquals(200, r.status());
        assertEquals("2027-02", r.text("month"));
        assertEquals(2, r.body().get("claimCount").asInt());
        assertEquals(42500L, r.number("grandTotalCents"));
        JsonNode categories = r.body().get("categories");
        assertEquals(4, categories.size());
        String[] names = {"MEAL", "TRAVEL", "LODGING", "OTHER"};
        int[] counts = {2, 1, 1, 0};
        long[] totals = {7500, 20000, 15000, 0};
        for (int i = 0; i < 4; i++) {
            assertEquals(names[i], categories.get(i).get("category").asText());
            assertEquals(counts[i], categories.get(i).get("lineCount").asInt());
            assertEquals(totals[i], categories.get(i).get("totalCents").asLong());
        }

        r = get("/api/reports/spending?month=2027-03", "fay", "FINANCE");
        assertEquals(1, r.body().get("claimCount").asInt());
        assertEquals(2000L, r.number("grandTotalCents"));
        assertEquals(1, r.body().get("categories").get(0).get("lineCount").asInt());
        assertEquals(2000L, r.body().get("categories").get(0).get("totalCents").asLong());
        r = get("/api/reports/spending?month=2027-04", "fay", "FINANCE");
        assertEquals(0, r.body().get("claimCount").asInt());
        assertEquals(0L, r.number("grandTotalCents"));
        assertEquals(4, r.body().get("categories").size());
    }
}
