import { useEffect, useState } from "react";
import { fetchInvoices, fetchSummary, recordPayment, sendInvoice, voidInvoice } from "./api.js";

const STATUSES = ["", "draft", "sent", "partial", "paid", "void"];

function money(cents) {
  return (cents / 100).toLocaleString(undefined, { style: "currency", currency: "USD" });
}

export default function InvoiceBoard({ user, refresh }) {
  const [filters, setFilters] = useState({ status: "", q: "", overdue: false, page: 1 });
  const [data, setData] = useState({ items: [], total: 0, pages: 0 });
  const [summary, setSummary] = useState(null);
  const [error, setError] = useState("");
  const [tick, setTick] = useState(0);

  useEffect(() => {
    fetchInvoices(user, filters)
      .then((result) => {
        setData(result);
        setError("");
      })
      .catch((err) => setError(err.message));
    fetchSummary(user)
      .then(setSummary)
      .catch(() => setSummary(null));
  }, [user, filters, refresh, tick]);

  function change(patch) {
    setFilters((current) => ({ ...current, page: 1, ...patch }));
  }

  async function act(action) {
    try {
      await action();
      setTick((n) => n + 1);
    } catch (err) {
      setError(err.message);
    }
  }

  return (
    <section>
      {summary && (
        <p className="summary">
          Outstanding {money(summary.outstandingCents)} · 1-30 days late{" "}
          {money(summary.aging.days1to30.balanceCents)} · 31+ days late{" "}
          {money(summary.aging.days31plus.balanceCents)}
        </p>
      )}
      <div className="filters">
        <select value={filters.status} onChange={(e) => change({ status: e.target.value })}>
          {STATUSES.map((status) => (
            <option key={status} value={status}>
              {status || "all except void"}
            </option>
          ))}
        </select>
        <input
          placeholder="Search customer"
          value={filters.q}
          onChange={(e) => change({ q: e.target.value })}
        />
        <label>
          <input
            type="checkbox"
            checked={filters.overdue}
            onChange={(e) => change({ overdue: e.target.checked })}
          />
          Overdue only
        </label>
      </div>
      {error && <p className="error">{error}</p>}
      <ul>
        {data.items.map((invoice) => (
          <li key={invoice.id}>
            <strong>{invoice.customer}</strong> · due {invoice.dueDate} · {invoice.status} ·{" "}
            {money(invoice.totalCents)} (balance {money(invoice.balanceCents)})
            {invoice.status === "draft" && (
              <button onClick={() => act(() => sendInvoice(user, invoice.id))}>Send</button>
            )}
            {(invoice.status === "sent" || invoice.status === "partial") && (
              <button
                onClick={() =>
                  act(() => recordPayment(user, invoice.id, { amountCents: invoice.balanceCents }))
                }
              >
                Pay in full
              </button>
            )}
            {["draft", "sent"].includes(invoice.status) && (
              <button onClick={() => act(() => voidInvoice(user, invoice.id))}>Void</button>
            )}
          </li>
        ))}
      </ul>
      <div className="pager">
        <button disabled={filters.page <= 1} onClick={() => setFilters({ ...filters, page: filters.page - 1 })}>
          Previous
        </button>
        <span>
          Page {filters.page} of {Math.max(data.pages, 1)} · {data.total} invoices
        </span>
        <button
          disabled={filters.page >= data.pages}
          onClick={() => setFilters({ ...filters, page: filters.page + 1 })}
        >
          Next
        </button>
      </div>
    </section>
  );
}
