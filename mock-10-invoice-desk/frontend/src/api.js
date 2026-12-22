const BASE = "/api/invoices";

async function handle(response) {
  const body = await response.json();
  if (!response.ok) {
    throw new Error(body.error || "Request failed");
  }
  return body;
}

function call(method, path, user, payload) {
  const headers = { "X-User-Id": user };
  const options = { method, headers };
  if (payload !== undefined) {
    headers["Content-Type"] = "application/json";
    options.body = JSON.stringify(payload);
  }
  return fetch(`${BASE}${path}`, options).then(handle);
}

export function fetchInvoices(
  user,
  { status, q, overdue, asOf, dueFrom, dueTo, sort = "dueDate", order = "asc", page = 1, pageSize = 5 } = {}
) {
  const params = new URLSearchParams({ sort, order, page, pageSize });
  if (status) params.set("status", status);
  if (q) params.set("q", q);
  if (overdue) params.set("overdue", "true");
  if (asOf) params.set("asOf", asOf);
  if (dueFrom) params.set("dueFrom", dueFrom);
  if (dueTo) params.set("dueTo", dueTo);
  return call("GET", `/?${params}`, user);
}

export function createInvoice(user, { customer, dueDate, items, discountPercent }) {
  return call("POST", "/", user, { customer, dueDate, items, discountPercent });
}

export function updateInvoice(user, invoiceId, changes) {
  return call("PATCH", `/${invoiceId}`, user, changes);
}

export function sendInvoice(user, invoiceId) {
  return call("POST", `/${invoiceId}/send`, user);
}

export function voidInvoice(user, invoiceId) {
  return call("POST", `/${invoiceId}/void`, user);
}

export function recordPayment(user, invoiceId, { amountCents, method }) {
  return call("POST", `/${invoiceId}/payments`, user, { amountCents, method });
}

export function fetchSummary(user, asOf) {
  const query = asOf ? `?asOf=${asOf}` : "";
  return call("GET", `/summary${query}`, user);
}
