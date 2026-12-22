const { OPEN_STATUSES } = require("./workflow");

function balanceOf(invoice) {
  return invoice.totalCents - invoice.paidCents;
}

function isOpenForPayment(invoice) {
  return OPEN_STATUSES.includes(invoice.status);
}

/** Adds a payment to the invoice and moves it to partial or paid. Does not save. */
function applyPayment(invoice, { amountCents, method }, userId) {
  invoice.payments.push({ amountCents, method, recordedBy: userId });
  invoice.paidCents += amountCents;
  if (balanceOf(invoice) === 0) {
    invoice.status = "paid";
    invoice.settledAt = new Date();
  } else {
    invoice.status = "partial";
  }
  return invoice.payments[invoice.payments.length - 1];
}

module.exports = { balanceOf, isOpenForPayment, applyPayment };
