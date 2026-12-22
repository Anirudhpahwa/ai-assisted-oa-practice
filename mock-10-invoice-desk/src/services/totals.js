const TAX_PERCENT = 8;

/** A percentage of an amount in cents. */
function percentOf(amountCents, percent) {
  return Math.floor((amountCents * percent) / 100);
}

/** Money figures for a list of items and a discount percentage. */
function computeTotals(items, discountPercent) {
  const subtotalCents = items.reduce((sum, item) => sum + item.quantity * item.unitPriceCents, 0);
  const discountCents = percentOf(subtotalCents, discountPercent);
  const taxableCents = subtotalCents - discountCents;
  const taxCents = percentOf(taxableCents, TAX_PERCENT);
  return { subtotalCents, discountCents, taxCents, totalCents: taxableCents + taxCents };
}

module.exports = { TAX_PERCENT, computeTotals };
