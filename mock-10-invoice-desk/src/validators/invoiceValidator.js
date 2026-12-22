const { HttpError } = require("../errors");
const { parseDay } = require("./dates");

const MAX_ITEMS = 20;
const ITEM_MESSAGE =
  "each item needs a description of 1 to 80 characters, a whole quantity from 1 to 1000 and a whole unitPriceCents from 0 to 10000000";

function bad(message) {
  return new HttpError(400, message);
}

function isWhole(value, min, max) {
  return Number.isInteger(value) && value >= min && value <= max;
}

function readCustomer(raw) {
  const customer = typeof raw === "string" ? raw.trim() : "";
  if (customer.length < 2 || customer.length > 60) {
    throw bad("customer must be 2 to 60 characters");
  }
  return customer;
}

function readItem(raw) {
  if (raw === null || typeof raw !== "object") throw bad(ITEM_MESSAGE);
  const description = typeof raw.description === "string" ? raw.description.trim() : "";
  if (
    description.length < 1 ||
    description.length > 80 ||
    !isWhole(raw.quantity, 1, 1000) ||
    !isWhole(raw.unitPriceCents, 0, 10000000)
  ) {
    throw bad(ITEM_MESSAGE);
  }
  return { description, quantity: raw.quantity, unitPriceCents: raw.unitPriceCents };
}

function readItems(raw) {
  if (raw === undefined) return [];
  if (!Array.isArray(raw) || raw.length > MAX_ITEMS) {
    throw bad("items must be a list of at most 20 items");
  }
  return raw.map(readItem);
}

function readDiscount(raw) {
  if (raw === undefined) return 0;
  if (!isWhole(raw, 0, 50)) throw bad("discountPercent must be an integer from 0 to 50");
  return raw;
}

function readDueDate(raw) {
  const date = parseDay(raw);
  if (!date) throw bad("dueDate must be a date in YYYY-MM-DD format");
  return date;
}

/** Reads the body of POST /api/invoices. */
function readNewInvoice(body) {
  return {
    customer: readCustomer(body.customer),
    items: readItems(body.items),
    discountPercent: readDiscount(body.discountPercent),
    dueDate: readDueDate(body.dueDate),
  };
}

/** Reads the body of PATCH /api/invoices/:id into the fields that were sent. */
function readChanges(body) {
  const changes = {};
  if (body.customer !== undefined) changes.customer = readCustomer(body.customer);
  if (body.items !== undefined) changes.items = readItems(body.items);
  if (body.dueDate !== undefined) changes.dueDate = readDueDate(body.dueDate);
  changes.discountPercent = readDiscount(body.discountPercent);
  return changes;
}

module.exports = { readNewInvoice, readChanges };
