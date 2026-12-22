# Invoice Desk (React + Node.js)

An internal billing tool for a small agency. Staff draft invoices with line items, send them, record payments as they arrive, and check a summary of what is still owed and how late it is.

The React app lives in `frontend/`, the Express + Mongoose API in `src/`. The backend is what the tests cover.

## Who is acting

Every request must carry the `X-User-Id` header with the acting person's id. The value is trimmed. If the header is missing or empty after trimming, the response is `401` with `{ "error": "X-User-Id header required" }`.

Each person only ever sees their own invoices. An `:id` that does not exist, is not a real id, or belongs to someone else counts as not found: `404` with `{ "error": "invoice not found" }`.

All errors are JSON: `{ "error": "<message>" }`. Where a message is given below it is exact.

## Data

All money is whole cents. Dates are `YYYY-MM-DD` strings (calendar days, UTC); a value such as `2027-02-30` or `2027-3-1` is not a valid date.

**Invoice**

| Field | Rules |
|---|---|
| `customer` | text, trimmed, 2 to 60 characters |
| `items` | list of at most 20 items, default `[]` |
| `discountPercent` | whole number from 0 to 50 (both ends allowed; a number given as text is not accepted), default `0` |
| `dueDate` | a valid date |
| `status` | `draft`, `sent`, `partial`, `paid` or `void`; new invoices are `draft` |

**Item**

| Field | Rules |
|---|---|
| `description` | text, trimmed, 1 to 80 characters |
| `quantity` | whole number from 1 to 1000 |
| `unitPriceCents` | whole number from 0 to 10000000 |

**Money figures.** Every invoice carries these, always consistent with its items and discount:

- `subtotalCents`: the sum of `quantity * unitPriceCents` over the items.
- `discountCents`: `discountPercent` percent of the subtotal, rounded to the nearest cent (halves round up).
- `taxCents`: 8 percent of (subtotal minus discount), rounded to the nearest cent (halves round up).
- `totalCents`: subtotal minus discount plus tax.
- `paidCents`: the sum of the invoice's payments. `balanceCents`: `totalCents` minus `paidCents`.

**Status workflow**

```
draft ──send──▶ sent ──payments──▶ partial ──payments──▶ paid
  │               │
  └──void──▶ void ◀┘
```

`draft` can become `sent` or `void`. `sent` can become `partial`, `paid` or `void`. `partial` can only become `paid`. `paid` and `void` are final. In particular, an invoice that has received a payment can no longer be voided.

## Endpoints

All paths start with `/api/invoices`.

### Invoice response shape

```json
{
  "id": "65f1c0a2b7d4e9a1c3f5b801",
  "customer": "Northwind Traders",
  "items": [{ "description": "Design work", "quantity": 2, "unitPriceCents": 1999 }],
  "discountPercent": 10,
  "status": "partial",
  "dueDate": "2027-03-15",
  "subtotalCents": 3998,
  "discountCents": 400,
  "taxCents": 288,
  "totalCents": 3886,
  "paidCents": 1000,
  "balanceCents": 2886,
  "payments": [
    { "id": "65f1c0a2b7d4e9a1c3f5b802", "amountCents": 1000, "method": "card", "recordedBy": "olivia", "paidAt": "2027-03-01T10:00:00.000Z" }
  ],
  "sentAt": "2027-02-20T09:30:00.000Z",
  "paidAt": null,
  "voidedAt": null,
  "createdAt": "2027-02-18T08:00:00.000Z"
}
```

`sentAt` is set when the invoice is sent, `paidAt` when a payment brings the balance to zero, `voidedAt` when it is voided. Until then each is `null`.

### POST `/`

Creates a draft invoice. Body fields: `customer` and `dueDate` (required), `items`, `discountPercent`. The money figures are calculated from the items and discount.

- `400` when a field breaks its rule. Checked in this order, first failure reported:
  - `customer must be 2 to 60 characters`
  - `items must be a list of at most 20 items` (also used when `items` is not a list)
  - `each item needs a description of 1 to 80 characters, a whole quantity from 1 to 1000 and a whole unitPriceCents from 0 to 10000000`
  - `discountPercent must be an integer from 0 to 50`
  - `dueDate must be a date in YYYY-MM-DD format`
- `201` with the invoice. The owner is the acting user.

### GET `/`

Lists the acting user's invoices.

Query parameters (all optional):

| Parameter | Meaning |
|---|---|
| `status` | one of `draft`, `sent`, `partial`, `paid`, `void`; only invoices with that status. Without it, `void` invoices are left out. |
| `q` | the customer name contains this text, ignoring case |
| `overdue` | `true` keeps only invoices that are `sent` or `partial` and whose `dueDate` is before `asOf`. An invoice due on `asOf` itself is not overdue. `false` has no effect. |
| `asOf` | the date used by `overdue`, default today (UTC) |
| `dueFrom`, `dueTo` | only invoices whose `dueDate` is on or after `dueFrom` and on or before `dueTo` |
| `sort` | `dueDate` (default) or `totalCents` |
| `order` | `asc` (default) or `desc` |
| `page` | page number from 1, default `1` |
| `pageSize` | invoices per page, 1 to 50, default `10` |

All filters combine. Invoices with equal sort values are ordered by creation, oldest first, in both directions.

- `400` when a parameter is invalid. Checked in this order, first failure reported:
  - `status must be draft, sent, partial, paid or void`
  - `sort must be dueDate or totalCents`
  - `order must be asc or desc`
  - `dueFrom must be a date in YYYY-MM-DD format` / `dueTo must be a date in YYYY-MM-DD format`
  - `dueFrom must not be after dueTo`
  - `overdue must be true or false`
  - `asOf must be a date in YYYY-MM-DD format`
  - `page must be a positive integer`
  - `pageSize must be an integer from 1 to 50`
- `200` with:

```json
{
  "items": [ /* invoices, shaped as above */ ],
  "page": 1,
  "pageSize": 10,
  "total": 25,
  "pages": 3
}
```

`total` counts every invoice matching the filters, not just the ones on this page. `pages` is `total` divided by `pageSize`, rounded up (`0` when `total` is `0`).

### GET `/summary`

Figures across all of the acting user's invoices. Optional query parameter `asOf` (a date, default today in UTC); an invalid value is `400` `asOf must be a date in YYYY-MM-DD format`.

```json
{
  "asOf": "2027-03-31",
  "counts": { "draft": 1, "sent": 4, "partial": 2, "paid": 1, "void": 1 },
  "invoicedCents": 40000,
  "collectedCents": 11000,
  "outstandingCents": 29000,
  "aging": {
    "current": { "count": 2, "balanceCents": 14000 },
    "days1to30": { "count": 2, "balanceCents": 7000 },
    "days31plus": { "count": 2, "balanceCents": 8000 }
  }
}
```

- `counts`: how many invoices have each status.
- `invoicedCents`: the sum of `totalCents` over `sent`, `partial` and `paid` invoices. `draft` and `void` invoices are not counted.
- `collectedCents`: the sum of `paidCents` over those same invoices.
- `outstandingCents`: `invoicedCents` minus `collectedCents`.
- `aging`: the `sent` and `partial` invoices, grouped by how many whole days `asOf` is after their `dueDate`. Zero days or fewer (due on or after `asOf`) is `current`; 1 to 30 days is `days1to30`; 31 days or more is `days31plus`. Each group reports how many invoices it holds and the sum of their balances.

### GET `/:id`

`200` with the invoice, `404` if it is not the user's.

### PATCH `/:id`

Edits a draft. Any of `customer`, `items`, `discountPercent`, `dueDate` may be sent; fields that are not sent keep their current value. Sending `items` replaces the whole list. The money figures are recalculated.

- `404` as described above.
- `409` `only draft invoices can be edited` when the invoice is not a draft.
- `400` when a sent field breaks its rule, with the same messages as on create.
- `200` with the invoice.

### POST `/:id/send`

Moves a draft to `sent` and records `sentAt`.

- `409` `invoice is not a draft` when it is not a draft.
- `409` `invoice has no items` when it has no items.
- `200` with the invoice.

### POST `/:id/void`

Moves an invoice to `void` according to the workflow and records `voidedAt`.

- `409` `invoice cannot be voided` when the workflow does not allow it.
- `200` with the invoice.

### POST `/:id/payments`

Records a payment. Body: `amountCents` (required), `method` (`card`, `transfer` or `cash`, default `transfer`).

- `400` `amountCents must be a positive integer` (a number given as text is not accepted).
- `400` `method must be card, transfer or cash`.
- `409` `invoice is not open for payment` unless the invoice is `sent` or `partial`.
- `409` `payment exceeds the balance` when `amountCents` is more than the balance. Paying exactly the balance is allowed. Nothing is changed on a `409`.
- `201` with `{ "invoice": <invoice>, "payment": <the new payment> }`. The payment is added with `recordedBy` set to the acting user, `paidCents` goes up, and the status becomes `paid` (and `paidAt` is set) when the balance reaches zero, otherwise `partial`.

Checks run in the order listed: `404`, then `400`, then the two `409`s.

## Running the tests

From the project root:

```
npm install
npm test
```

The tests start their own in-memory MongoDB. The first run downloads a MongoDB binary (about 100 MB), so allow a little time and an internet connection for it.
