const { HttpError } = require("../errors");
const { parseDay, today } = require("./dates");

const STATUSES = ["draft", "sent", "partial", "paid", "void"];
const SORTS = ["dueDate", "totalCents"];
const DEFAULT_PAGE_SIZE = 10;
const MAX_PAGE_SIZE = 50;

function bad(message) {
  return new HttpError(400, message);
}

function text(raw) {
  return typeof raw === "string" ? raw : "";
}

function parseWhole(raw, fallback, max, message) {
  if (raw === undefined || raw === "") return fallback;
  if (typeof raw !== "string" || !/^\d+$/.test(raw)) throw bad(message);
  const value = Number(raw);
  if (value < 1 || value > max) throw bad(message);
  return value;
}

function parseDayParam(raw, name) {
  if (raw === undefined || raw === "") return null;
  const date = parseDay(raw);
  if (!date) throw bad(`${name} must be a date in YYYY-MM-DD format`);
  return date;
}

function parseFlag(raw, name) {
  if (raw === undefined || raw === "") return false;
  if (raw !== "true" && raw !== "false") throw bad(`${name} must be true or false`);
  return Boolean(raw);
}

/** Reads the query string of GET /api/invoices into typed filters, sorting and paging. */
function parseListParams(query) {
  const status = text(query.status);
  if (status !== "" && !STATUSES.includes(status)) {
    throw bad("status must be draft, sent, partial, paid or void");
  }
  const sort = text(query.sort) || "dueDate";
  if (!SORTS.includes(sort)) throw bad("sort must be dueDate or totalCents");
  const order = text(query.order) || "asc";
  if (order !== "asc" && order !== "desc") throw bad("order must be asc or desc");
  const dueFrom = parseDayParam(query.dueFrom, "dueFrom");
  const dueTo = parseDayParam(query.dueTo, "dueTo");
  if (dueFrom && dueTo && dueFrom > dueTo) throw bad("dueFrom must not be after dueTo");
  return {
    status: status || null,
    q: text(query.q).trim(),
    overdue: parseFlag(query.overdue, "overdue"),
    asOf: parseDayParam(query.asOf, "asOf") || today(),
    dueFrom,
    dueTo,
    sort,
    order,
    page: parseWhole(query.page, 1, Number.MAX_SAFE_INTEGER, "page must be a positive integer"),
    pageSize: parseWhole(
      query.pageSize,
      DEFAULT_PAGE_SIZE,
      MAX_PAGE_SIZE,
      "pageSize must be an integer from 1 to 50"
    ),
  };
}

module.exports = { parseListParams };
