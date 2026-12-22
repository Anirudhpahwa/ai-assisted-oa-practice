import { useState } from "react";
import InvoiceBoard from "./InvoiceBoard.jsx";
import { createInvoice } from "./api.js";

export default function App() {
  const [user, setUser] = useState("olivia");
  const [customer, setCustomer] = useState("");
  const [dueDate, setDueDate] = useState("");
  const [discountPercent, setDiscountPercent] = useState(0);
  const [message, setMessage] = useState("");
  const [refresh, setRefresh] = useState(0);

  async function submit(event) {
    event.preventDefault();
    try {
      const created = await createInvoice(user, {
        customer,
        dueDate,
        items: [],
        discountPercent: Number(discountPercent),
      });
      setMessage(`Created a draft invoice for ${created.customer}`);
      setCustomer("");
      setRefresh((n) => n + 1);
    } catch (err) {
      setMessage(err.message);
    }
  }

  return (
    <main>
      <h1>Invoice desk</h1>
      <label>
        Signed in as <input value={user} onChange={(e) => setUser(e.target.value)} />
      </label>
      <form onSubmit={submit}>
        <input placeholder="Customer" value={customer} onChange={(e) => setCustomer(e.target.value)} />
        <input type="date" value={dueDate} onChange={(e) => setDueDate(e.target.value)} />
        <input
          type="number"
          min="0"
          max="50"
          value={discountPercent}
          onChange={(e) => setDiscountPercent(e.target.value)}
        />
        <button type="submit">Create invoice</button>
      </form>
      {message && <p>{message}</p>}
      <InvoiceBoard user={user} refresh={refresh} />
    </main>
  );
}
