const Invoice = require("../models/Invoice");
const { daysOverdue, bucketFor, emptyBuckets } = require("./aging");
const { OPEN_STATUSES } = require("./workflow");

/** Counts, money totals and the aging of open balances for one owner's invoices. */
async function buildSummary(owner, asOf) {
  const invoices = await Invoice.find({ owner }).lean();
  const counts = { draft: 0, sent: 0, partial: 0, paid: 0, void: 0 };
  const aging = emptyBuckets();
  let invoicedCents = 0;
  let collectedCents = 0;
  for (const invoice of invoices) {
    counts[invoice.status] += 1;
    if (invoice.status === "draft" || invoice.status === "void") continue;
    invoicedCents += invoice.totalCents;
    collectedCents += invoice.paidCents;
    if (OPEN_STATUSES.includes(invoice.status)) {
      const bucket = aging[bucketFor(daysOverdue(invoice.dueDate, asOf))];
      bucket.count += 1;
      bucket.balanceCents += invoice.totalCents - invoice.paidCents;
    }
  }
  return {
    counts,
    invoicedCents,
    collectedCents,
    outstandingCents: invoicedCents - collectedCents,
    aging,
  };
}

module.exports = { buildSummary };
