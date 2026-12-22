const Invoice = require("../models/Invoice");
const { HttpError, isObjectId } = require("../errors");

/** Loads the invoice named by :id onto req.invoice, if it belongs to the acting user. */
async function loadInvoice(req, res, next) {
  const invoice = isObjectId(req.params.id)
    ? await Invoice.findOne({ _id: req.params.id, owner: req.userId })
    : null;
  if (!invoice) {
    throw new HttpError(404, "invoice not found");
  }
  req.invoice = invoice;
  next();
}

module.exports = { loadInvoice };
