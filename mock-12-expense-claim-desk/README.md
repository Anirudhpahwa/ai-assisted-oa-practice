# Expense Claim Desk (Spring Boot)

An internal tool for reimbursing staff expenses. Employees draft a claim, add expense lines with receipts, and submit it. Managers and finance approve or reject it within their approval limits, finance marks approved claims as paid, and a monthly report shows spending per category.

The code lives in `src/main/java/com/example/expenses`, the tests in `src/test/java`. The tests call the HTTP API described below, so the whole app is covered by them.

## Who is acting

Every request must carry two headers:

- `X-User`: the acting person's name. The value is trimmed. If it is missing or empty after trimming, the response is `401` with `{ "error": "X-User header required" }`.
- `X-Role`: `EMPLOYEE`, `MANAGER` or `FINANCE`, any upper/lower case, trimmed. When the header is missing or empty the role is `EMPLOYEE`. Any other value is `400` with `role must be EMPLOYEE, MANAGER or FINANCE`. The user header is checked first.

All errors are JSON: `{ "error": "<message>" }`. Where a message is given below it is exact. A claim `{id}` that does not exist is `404` with `claim not found`; an `{id}` or `{lineId}` in a path that is not a number is `404` with `not found`.

## Data

**Claim**

| Field | Rules |
|---|---|
| `claimant` | the `X-User` of whoever created it |
| `title` | text, trimmed, 3 to 80 characters |
| `status` | `DRAFT`, `SUBMITTED`, `APPROVED`, `REJECTED` or `PAID`; new claims are `DRAFT` |
| `totalCents` | the sum of `amountCents` over the claim's lines, `0` when it has none. It always matches the lines. |
| `submittedAt`, `decidedBy`, `decidedAt`, `decisionNote`, `paidAt` | set by the steps below, otherwise `null` |

**Line**

| Field | Rules |
|---|---|
| `category` | `MEAL`, `TRAVEL`, `LODGING` or `OTHER`, any upper/lower case, trimmed; returned in upper case |
| `description` | text, trimmed, 1 to 80 characters |
| `amountCents` | whole number of 1 or more, and at most the limit of its category: `MEAL` 7500, `TRAVEL` 50000, `LODGING` 30000, `OTHER` 10000 (the limit itself is allowed) |
| `spentOn` | a real date `YYYY-MM-DD`, not later than today (today itself is allowed; the date is taken in UTC) |
| `receiptNo` | optional text, trimmed, at most 40 characters; empty after trimming counts as none (`null`) |

Claim response shape (used by every endpoint that returns a claim):

```json
{
  "id": 7,
  "claimant": "ana",
  "title": "Berlin trip",
  "status": "SUBMITTED",
  "totalCents": 20500,
  "lines": [
    { "id": 12, "category": "MEAL", "description": "Lunch", "amountCents": 2500, "spentOn": "2027-02-26", "receiptNo": "R-100" },
    { "id": 13, "category": "TRAVEL", "description": "Train to Berlin", "amountCents": 18000, "spentOn": "2027-02-27", "receiptNo": null }
  ],
  "submittedAt": "2027-03-01T12:00:00Z",
  "decidedBy": null,
  "decidedAt": null,
  "decisionNote": null,
  "paidAt": null,
  "createdAt": "2027-02-28T09:00:00Z"
}
```

`lines` are in the order they were added. Times are UTC.

**Receipts.** A receipt number can be claimed once. Adding a line whose `receiptNo` is already on a line of any other claim by the same person, or of the same claim, is refused, unless that claim is `REJECTED`. Receipt numbers are compared ignoring upper/lower case. Two different people may use the same receipt number.

## Endpoints

### POST `/api/claims`

Creates a draft claim. Body: `title`.

- `400` `title must be 3 to 80 characters`.
- `201` with the claim (no lines, `totalCents` 0, `createdAt` is now).

### GET `/api/claims/{id}`

`200` with the claim. The claimant, a `MANAGER` and `FINANCE` may read it; anyone else gets `403` with `not allowed to view this claim`.

### GET `/api/claims`

Lists claims, newest first by `createdAt`; claims with the same `createdAt` are ordered with the highest `id` first. An `EMPLOYEE` only ever sees their own claims, whatever the query says. `MANAGER` and `FINANCE` see everyone's.

Query parameters (all optional, all conditions apply together):

| Parameter | Meaning |
|---|---|
| `claimant` | only claims of this person (exact match, trimmed) |
| `status` | one of the five statuses, any case |
| `minTotal` | only claims whose `totalCents` is this or more, whole number of 0 or more |
| `q` | the title contains this text, ignoring case |
| `page` | page number from 0, default `0` |
| `size` | claims per page, 1 to 100, default `20` |

- `400` when a parameter is invalid. Checked in this order, first failure reported: `status must be DRAFT, SUBMITTED, APPROVED, REJECTED or PAID`, `minTotal must be a whole number of 0 or more`, `page must be zero or a positive integer`, `size must be an integer from 1 to 100`.
- `200` with `{ "items": [ ...claims... ], "page": 0, "size": 20, "totalElements": 6, "totalPages": 1 }`. `totalElements` counts all matching claims, not just this page; `totalPages` is that count divided by `size`, rounded up.

### POST `/api/claims/{id}/lines`

Adds a line to a draft claim. Body: `category`, `description`, `amountCents`, `spentOn`, and optionally `receiptNo`. The claim's `totalCents` is updated.

Checked in this order, first failure reported:

1. `404` `claim not found`.
2. `403` `only the claimant can change this claim` unless the acting user is the claimant.
3. `409` `claim is not a draft`.
4. `400`, in this order: `category must be MEAL, TRAVEL, LODGING or OTHER`, `description must be 1 to 80 characters`, `amountCents must be a whole number of 1 or more`, `amountCents must not exceed <limit> for <CATEGORY>` (for example `amountCents must not exceed 7500 for MEAL`), `spentOn must be a date formatted YYYY-MM-DD`, `spentOn must not be in the future`, `receiptNo must be at most 40 characters`.
5. `409` `receipt already claimed`.

`201` with the claim.

### DELETE `/api/claims/{id}/lines/{lineId}`

Removes a line from a draft claim and updates `totalCents`. `404` `claim not found`, `403` and `409` as above, then `404` `line not found` when `lineId` is not a line of this claim. `200` with the claim.

### POST `/api/claims/{id}/submit`

Moves a draft to `SUBMITTED` and records `submittedAt`. `404`, `403` (claimant only) and `409` `claim is not a draft` as above, then `409` `claim has no lines`. `200` with the claim.

### POST `/api/claims/{id}/decision`

A manager or finance approves or rejects a submitted claim. Body: `decision` (`APPROVE` or `REJECT`, any case, trimmed) and `note`.

Checked in this order, first failure reported:

1. `404` `claim not found`.
2. `403` `only managers and finance can decide` for role `EMPLOYEE`.
3. `400` `decision must be APPROVE or REJECT`.
4. `400` `note is required when rejecting`, when rejecting without a note (empty after trimming counts as none).
5. `403` `you cannot decide your own claim`.
6. `409` `claim is not submitted`.
7. `403` `amount above your approval limit`, when approving: a `MANAGER` may approve claims with a `totalCents` of 100000 or less (100000 itself is allowed); `FINANCE` has no limit. Rejecting has no limit.

On success the status becomes `APPROVED` or `REJECTED`, `decidedBy` is the acting user, `decidedAt` is now and `decisionNote` is the trimmed note (`null` when there is none). `200` with the claim.

### POST `/api/claims/{id}/pay`

Finance marks an approved claim as paid. `404` `claim not found`, then `403` `only finance can mark a claim paid` for any other role, then `409` `claim is not approved`. The status becomes `PAID` and `paidAt` is now; the decision fields are unchanged. `200` with the claim.

### GET `/api/reports/spending?month=YYYY-MM`

Spending for one month. Only `MANAGER` and `FINANCE` may read it (`403` `only managers and finance can read reports`); `month` is required and must be a real year and month, otherwise `400` `month must be formatted YYYY-MM`.

The report covers the lines whose `spentOn` falls in that month and that belong to claims that are `APPROVED` or `PAID`. Lines of claims in any other status are left out.

```json
{
  "month": "2027-02",
  "claimCount": 2,
  "grandTotalCents": 42500,
  "categories": [
    { "category": "MEAL", "lineCount": 2, "totalCents": 7500 },
    { "category": "TRAVEL", "lineCount": 1, "totalCents": 20000 },
    { "category": "LODGING", "lineCount": 1, "totalCents": 15000 },
    { "category": "OTHER", "lineCount": 0, "totalCents": 0 }
  ]
}
```

- `categories` always has all four categories, in the order `MEAL`, `TRAVEL`, `LODGING`, `OTHER`, with zeros when there is nothing.
- `claimCount`: how many different claims have at least one line in the report.
- `grandTotalCents`: the sum of the four `totalCents`.

## Running the tests

You need JDK 17 or newer. From the project root:

```
mvnw.cmd test        (Windows)
sh mvnw test         (macOS / Linux)
```

The first run downloads Maven and the project's libraries, so allow a minute and an internet connection. Later runs are faster. There is nothing else to install or start. The tests use a fixed clock, so the result does not depend on the date you run them.
