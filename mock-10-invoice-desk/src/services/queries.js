const Invoice = require("../models/Invoice");
const { OPEN_STATUSES } = require("./workflow");

function escapeRegex(text) {
  return text.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

/** Builds the Mongo filter for one owner's invoice list. */
function buildInvoiceFilter(owner, params) {
  const clauses = [{ owner }];
  clauses.push(params.status ? { status: params.status } : { status: { $ne: "void" } });
  if (params.q) {
    clauses.push({ customer: { $regex: escapeRegex(params.q), $options: "i" } });
  }
  if (params.dueFrom) clauses.push({ dueDate: { $gte: params.dueFrom } });
  if (params.dueUntil) clauses.push({ dueDate: { $lte: params.dueUntil } });
  if (params.overdue) {
    clauses.push({ status: { $in: OPEN_STATUSES } }, { dueDate: { $lt: params.asOf } });
  }
  return { $and: clauses };
}

async function listInvoices(owner, params) {
  const filter = buildInvoiceFilter(owner, params);
  const direction = params.order === "desc" ? -1 : 1;
  const total = await Invoice.countDocuments(filter);
  const items = await Invoice.find(filter)
    .sort({ [params.sort]: direction, _id: 1 })
    .skip((params.page - 1) * params.pageSize)
    .limit(params.pageSize);
  return { items, total };
}

module.exports = { listInvoices };
