const Invoice = require("../models/Invoice");
const { HttpError } = require("../errors");
const { readNewInvoice, readChanges } = require("../validators/invoiceValidator");
const { parseListParams } = require("../validators/listParams");
const { computeTotals } = require("../services/totals");
const { canMove } = require("../services/workflow");
const { listInvoices } = require("../services/queries");
const { serializeInvoice, serializePage } = require("../serializers");

async function create(req, res) {
  const input = readNewInvoice(req.body);
  const invoice = await Invoice.create({
    ...input,
    ...computeTotals(input.items, input.discountPercent),
    owner: req.userId,
  });
  res.status(201).json(serializeInvoice(invoice));
}

async function list(req, res) {
  const params = parseListParams(req.query);
  const { items, total } = await listInvoices(req.userId, params);
  res.json(serializePage(items.map(serializeInvoice), total, params));
}

function show(req, res) {
  res.json(serializeInvoice(req.invoice));
}

async function update(req, res) {
  const invoice = req.invoice;
  if (invoice.status !== "draft") {
    throw new HttpError(409, "only draft invoices can be edited");
  }
  const changes = readChanges(req.body);
  Object.assign(invoice, changes);
  if (changes.items) {
    Object.assign(invoice, computeTotals(invoice.items, invoice.discountPercent));
  }
  await invoice.save();
  res.json(serializeInvoice(invoice));
}

async function send(req, res) {
  const invoice = req.invoice;
  if (!canMove(invoice.status, "sent")) {
    throw new HttpError(409, "invoice is not a draft");
  }
  if (invoice.items.length === 0) {
    throw new HttpError(409, "invoice has no items");
  }
  invoice.status = "sent";
  invoice.sentAt = new Date();
  await invoice.save();
  res.json(serializeInvoice(invoice));
}

async function voidInvoice(req, res) {
  const invoice = req.invoice;
  if (!canMove(invoice.status, "void")) {
    throw new HttpError(409, "invoice cannot be voided");
  }
  invoice.status = "void";
  invoice.voidedAt = new Date();
  await invoice.save();
  res.json(serializeInvoice(invoice));
}

module.exports = { create, list, show, update, send, voidInvoice };
