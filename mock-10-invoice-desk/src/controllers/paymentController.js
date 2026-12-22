const { HttpError } = require("../errors");
const { readPayment } = require("../validators/paymentValidator");
const { balanceOf, isOpenForPayment, applyPayment } = require("../services/payments");
const { serializeInvoice, serializePayment } = require("../serializers");

async function create(req, res) {
  const invoice = req.invoice;
  const input = readPayment(req.body);
  if (!isOpenForPayment(invoice)) {
    throw new HttpError(409, "invoice is not open for payment");
  }
  if (input.amountCents > balanceOf(invoice)) {
    throw new HttpError(409, "payment exceeds the balance");
  }
  const payment = applyPayment(invoice, input, req.userId);
  await invoice.save();
  res.status(201).json({ invoice: serializeInvoice(invoice), payment: serializePayment(payment) });
}

module.exports = { create };
