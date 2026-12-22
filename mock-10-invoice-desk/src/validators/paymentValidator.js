const { HttpError } = require("../errors");

const METHODS = ["card", "transfer", "cash"];

/** Reads the body of POST /api/invoices/:id/payments. */
function readPayment(body) {
  const { amountCents } = body;
  if (!Number.isInteger(amountCents) || amountCents < 1) {
    throw new HttpError(400, "amountCents must be a positive integer");
  }
  const method = body.method === undefined ? "transfer" : body.method;
  if (!METHODS.includes(method)) {
    throw new HttpError(400, "method must be card, transfer or cash");
  }
  return { amountCents, method };
}

module.exports = { readPayment };
