const { connect, reset, disconnect, as, makeInvoice, Invoice } = require("./helpers");

beforeAll(connect);
afterEach(reset);
afterAll(disconnect);

const ITEM_MESSAGE =
  "each item needs a description of 1 to 80 characters, a whole quantity from 1 to 1000 and a whole unitPriceCents from 0 to 10000000";

const GOOD_ITEMS = [
  { description: " Design work ", quantity: 2, unitPriceCents: 1999 },
  { description: "Hosting", quantity: 1, unitPriceCents: 500 },
];

describe("invoice desk", () => {
  test("create invoice", async () => {
    let res = await as(null).post("/api/invoices").send({ customer: "Acme", dueDate: "2027-01-31" });
    expect(res.status).toBe(401);
    expect(res.body.error).toBe("X-User-Id header required");

    res = await as("olivia")
      .post("/api/invoices")
      .send({ customer: "  Northwind Traders ", dueDate: "2027-03-15", items: GOOD_ITEMS, discountPercent: 10 });
    expect(res.status).toBe(201);
    expect(res.body.customer).toBe("Northwind Traders");
    expect(res.body.items[0].description).toBe("Design work");
    expect(res.body.status).toBe("draft");
    expect(res.body.dueDate).toBe("2027-03-15");
    expect(res.body.discountPercent).toBe(10);
    expect(res.body.subtotalCents).toBe(4498);
    expect(res.body.discountCents).toBe(450);
    expect(res.body.taxCents).toBe(324);
    expect(res.body.totalCents).toBe(4372);
    expect(res.body.paidCents).toBe(0);
    expect(res.body.balanceCents).toBe(4372);
    expect(res.body.payments).toEqual([]);
    expect(res.body.sentAt).toBe(null);
    expect(res.body.paidAt).toBe(null);

    res = await as("olivia").post("/api/invoices").send({ customer: "Acme", dueDate: "2027-01-31" });
    expect(res.status).toBe(201);
    expect(res.body.items).toEqual([]);
    expect(res.body.discountPercent).toBe(0);
    expect(res.body.totalCents).toBe(0);

    const send = (body) => as("olivia").post("/api/invoices").send({ customer: "Acme", dueDate: "2027-01-31", ...body });

    res = await send({ customer: "A" });
    expect(res.status).toBe(400);
    expect(res.body.error).toBe("customer must be 2 to 60 characters");

    for (const dueDate of [undefined, "2027-02-30", "2027-3-1", "tomorrow"]) {
      res = await send({ dueDate });
      expect(res.status).toBe(400);
      expect(res.body.error).toBe("dueDate must be a date in YYYY-MM-DD format");
    }

    for (const discountPercent of [51, -1, 2.5, "10"]) {
      res = await send({ discountPercent });
      expect(res.status).toBe(400);
      expect(res.body.error).toBe("discountPercent must be an integer from 0 to 50");
    }

    res = await send({ items: "none" });
    expect(res.status).toBe(400);
    expect(res.body.error).toBe("items must be a list of at most 20 items");
    res = await send({ items: Array.from({ length: 21 }, () => ({ description: "Part", quantity: 1, unitPriceCents: 1 })) });
    expect(res.status).toBe(400);
    expect(res.body.error).toBe("items must be a list of at most 20 items");

    const badItems = [
      { description: "   ", quantity: 1, unitPriceCents: 100 },
      { description: "Part", quantity: 0, unitPriceCents: 100 },
      { description: "Part", quantity: 1001, unitPriceCents: 100 },
      { description: "Part", quantity: 1.5, unitPriceCents: 100 },
      { description: "Part", quantity: 1, unitPriceCents: -1 },
      { description: "Part", quantity: 1 },
    ];
    for (const item of badItems) {
      res = await send({ items: [item] });
      expect(res.status).toBe(400);
      expect(res.body.error).toBe(ITEM_MESSAGE);
    }

    expect(await Invoice.countDocuments()).toBe(2);
  });

  test("update invoice", async () => {
    let res = await as("olivia")
      .post("/api/invoices")
      .send({ customer: "Northwind Traders", dueDate: "2027-03-15", items: GOOD_ITEMS, discountPercent: 10 });
    const id = res.body.id;
    expect(res.body.totalCents).toBe(4372);

    res = await as("olivia").patch(`/api/invoices/${id}`).send({ customer: " Northwind Ltd " });
    expect(res.status).toBe(200);
    expect(res.body.customer).toBe("Northwind Ltd");
    expect(res.body.discountPercent).toBe(10);
    expect(res.body.dueDate).toBe("2027-03-15");
    expect(res.body.totalCents).toBe(4372);

    res = await as("olivia").patch(`/api/invoices/${id}`).send({ discountPercent: 20 });
    expect(res.status).toBe(200);
    expect(res.body.discountPercent).toBe(20);
    expect(res.body.subtotalCents).toBe(4498);
    expect(res.body.discountCents).toBe(900);
    expect(res.body.taxCents).toBe(288);
    expect(res.body.totalCents).toBe(3886);
    expect(res.body.balanceCents).toBe(3886);

    res = await as("olivia")
      .patch(`/api/invoices/${id}`)
      .send({ items: [{ description: "Support", quantity: 3, unitPriceCents: 1250 }], dueDate: "2027-04-01" });
    expect(res.status).toBe(200);
    expect(res.body.items).toEqual([{ description: "Support", quantity: 3, unitPriceCents: 1250 }]);
    expect(res.body.dueDate).toBe("2027-04-01");
    expect(res.body.discountPercent).toBe(20);
    expect(res.body.subtotalCents).toBe(3750);
    expect(res.body.discountCents).toBe(750);
    expect(res.body.taxCents).toBe(240);
    expect(res.body.totalCents).toBe(3240);

    res = await as("olivia").patch(`/api/invoices/${id}`).send({ items: [] });
    expect(res.status).toBe(200);
    expect(res.body.totalCents).toBe(0);
    expect(res.body.discountPercent).toBe(20);

    res = await as("olivia").patch(`/api/invoices/${id}`).send({ discountPercent: 60 });
    expect(res.status).toBe(400);
    expect(res.body.error).toBe("discountPercent must be an integer from 0 to 50");
    res = await as("olivia").patch(`/api/invoices/${id}`).send({ customer: "x" });
    expect(res.status).toBe(400);
    expect(res.body.error).toBe("customer must be 2 to 60 characters");

    res = await as("pat").patch(`/api/invoices/${id}`).send({ customer: "Pat Co" });
    expect(res.status).toBe(404);
    expect(res.body.error).toBe("invoice not found");
    res = await as("olivia").patch("/api/invoices/not-an-id").send({ customer: "Pat Co" });
    expect(res.status).toBe(404);

    const sent = await makeInvoice({ status: "sent" });
    res = await as("olivia").patch(`/api/invoices/${sent._id}`).send({ customer: "Changed" });
    expect(res.status).toBe(409);
    expect(res.body.error).toBe("only draft invoices can be edited");

    res = await as("olivia").get(`/api/invoices/${id}`);
    expect(res.status).toBe(200);
    expect(res.body.customer).toBe("Northwind Ltd");
  });

  test("send and void", async () => {
    let res = await as("olivia")
      .post("/api/invoices")
      .send({ customer: "Acme", dueDate: "2027-03-15", items: GOOD_ITEMS });
    const id = res.body.id;
    res = await as("pat").post(`/api/invoices/${id}/send`);
    expect(res.status).toBe(404);

    res = await as("olivia").post(`/api/invoices/${id}/send`);
    expect(res.status).toBe(200);
    expect(res.body.status).toBe("sent");
    expect(typeof res.body.sentAt).toBe("string");

    res = await as("olivia").post(`/api/invoices/${id}/send`);
    expect(res.status).toBe(409);
    expect(res.body.error).toBe("invoice is not a draft");

    res = await as("olivia").post("/api/invoices").send({ customer: "Empty Co", dueDate: "2027-03-15" });
    res = await as("olivia").post(`/api/invoices/${res.body.id}/send`);
    expect(res.status).toBe(409);
    expect(res.body.error).toBe("invoice has no items");

    res = await as("olivia").post(`/api/invoices/${id}/void`);
    expect(res.status).toBe(200);
    expect(res.body.status).toBe("void");
    expect(typeof res.body.voidedAt).toBe("string");
    expect(res.body.sentAt === null).toBe(false);

    res = await as("olivia").post(`/api/invoices/${id}/void`);
    expect(res.status).toBe(409);
    expect(res.body.error).toBe("invoice cannot be voided");

    const draft = await makeInvoice({ status: "draft" });
    res = await as("olivia").post(`/api/invoices/${draft._id}/void`);
    expect(res.status).toBe(200);
    expect(res.body.status).toBe("void");

    for (const status of ["partial", "paid"]) {
      const invoice = await makeInvoice({ status, paidCents: status === "paid" ? 10000 : 2000 });
      res = await as("olivia").post(`/api/invoices/${invoice._id}/void`);
      expect(res.status).toBe(409);
      expect(res.body.error).toBe("invoice cannot be voided");
      res = await as("olivia").post(`/api/invoices/${invoice._id}/send`);
      expect(res.status).toBe(409);
      expect(res.body.error).toBe("invoice is not a draft");
      expect((await Invoice.findById(invoice._id)).status).toBe(status);
    }
  });

  test("record payments", async () => {
    const invoice = await makeInvoice({ status: "sent", totalCents: 10000 });
    const path = `/api/invoices/${invoice._id}/payments`;

    let res = await as("pat").post(path).send({ amountCents: 100 });
    expect(res.status).toBe(404);

    res = await as("olivia").post(path).send({ amountCents: 2500, method: "card" });
    expect(res.status).toBe(201);
    expect(res.body.invoice.status).toBe("partial");
    expect(res.body.invoice.paidCents).toBe(2500);
    expect(res.body.invoice.balanceCents).toBe(7500);
    expect(res.body.invoice.paidAt).toBe(null);
    expect(res.body.invoice.payments.length).toBe(1);
    expect(res.body.payment.amountCents).toBe(2500);
    expect(res.body.payment.method).toBe("card");
    expect(res.body.payment.recordedBy).toBe("olivia");

    res = await as("olivia").post(path).send({ amountCents: 7500 });
    expect(res.status).toBe(201);
    expect(res.body.payment.method).toBe("transfer");
    expect(res.body.invoice.status).toBe("paid");
    expect(res.body.invoice.paidCents).toBe(10000);
    expect(res.body.invoice.balanceCents).toBe(0);
    expect(res.body.invoice.payments.length).toBe(2);
    expect(typeof res.body.invoice.paidAt).toBe("string");

    res = await as("olivia").post(path).send({ amountCents: 1 });
    expect(res.status).toBe(409);
    expect(res.body.error).toBe("invoice is not open for payment");

    const draft = await makeInvoice({ status: "draft" });
    res = await as("olivia").post(`/api/invoices/${draft._id}/payments`).send({ amountCents: 100 });
    expect(res.status).toBe(409);
    expect(res.body.error).toBe("invoice is not open for payment");

    const small = await makeInvoice({ status: "sent", totalCents: 5000 });
    const smallPath = `/api/invoices/${small._id}/payments`;
    res = await as("olivia").post(smallPath).send({ amountCents: 5001 });
    expect(res.status).toBe(409);
    expect(res.body.error).toBe("payment exceeds the balance");
    const stored = await Invoice.findById(small._id);
    expect(stored.paidCents).toBe(0);
    expect(stored.status).toBe("sent");
    expect(stored.payments.length).toBe(0);

    for (const amountCents of [0, -5, 10.5, "100", undefined]) {
      res = await as("olivia").post(smallPath).send({ amountCents });
      expect(res.status).toBe(400);
      expect(res.body.error).toBe("amountCents must be a positive integer");
    }
    res = await as("olivia").post(smallPath).send({ amountCents: 100, method: "bitcoin" });
    expect(res.status).toBe(400);
    expect(res.body.error).toBe("method must be card, transfer or cash");
  });

  test("list invoices", async () => {
    const a = await makeInvoice({ customer: "Acme", status: "sent", dueDate: "2027-02-10", totalCents: 5000 });
    const b = await makeInvoice({ customer: "Acme Labs", status: "partial", dueDate: "2027-02-20", totalCents: 7000, paidCents: 2000 });
    const c = await makeInvoice({ customer: "Bluebird", status: "paid", dueDate: "2027-01-15", totalCents: 3000, paidCents: 3000 });
    const d = await makeInvoice({ customer: "Cedar Co", status: "draft", dueDate: "2027-03-01", totalCents: 5000 });
    const e = await makeInvoice({ customer: "Delta", status: "void", dueDate: "2027-02-01", totalCents: 100 });
    const f = await makeInvoice({ customer: "Eastwind", status: "sent", dueDate: "2027-01-05", totalCents: 5000 });
    await makeInvoice({ owner: "pat", customer: "Acme West", status: "sent", dueDate: "2027-01-01", totalCents: 999 });
    const ids = (res) => res.body.items.map((item) => item.id);
    const idsOf = (...invoices) => invoices.map((invoice) => String(invoice._id));

    let res = await as("olivia").get("/api/invoices");
    expect(res.status).toBe(200);
    expect(ids(res)).toEqual(idsOf(f, c, a, b, d));
    expect(res.body.total).toBe(5);
    expect(res.body.page).toBe(1);
    expect(res.body.pageSize).toBe(10);
    expect(res.body.pages).toBe(1);
    expect(res.body.items[0].customer).toBe("Eastwind");
    expect(res.body.items[0].dueDate).toBe("2027-01-05");
    expect(res.body.items[0].balanceCents).toBe(5000);

    res = await as("olivia").get("/api/invoices?pageSize=2&page=2");
    expect(ids(res)).toEqual(idsOf(a, b));
    expect(res.body.total).toBe(5);
    expect(res.body.pageSize).toBe(2);
    expect(res.body.pages).toBe(3);
    res = await as("olivia").get("/api/invoices?pageSize=2&page=3");
    expect(ids(res)).toEqual(idsOf(d));
    res = await as("olivia").get("/api/invoices?pageSize=2&page=9");
    expect(ids(res)).toEqual([]);
    expect(res.body.total).toBe(5);

    res = await as("olivia").get("/api/invoices?status=void");
    expect(ids(res)).toEqual(idsOf(e));
    res = await as("olivia").get("/api/invoices?status=sent");
    expect(ids(res)).toEqual(idsOf(f, a));

    res = await as("olivia").get("/api/invoices?q=ACME");
    expect(ids(res)).toEqual(idsOf(a, b));
    expect(res.body.total).toBe(2);

    res = await as("olivia").get("/api/invoices?overdue=true&asOf=2027-02-15");
    expect(ids(res)).toEqual(idsOf(f, a));
    expect(res.body.total).toBe(2);
    res = await as("olivia").get("/api/invoices?overdue=true&asOf=2027-02-10");
    expect(ids(res)).toEqual(idsOf(f));
    res = await as("olivia").get("/api/invoices?overdue=false&asOf=2027-02-15");
    expect(ids(res)).toEqual(idsOf(f, c, a, b, d));
    res = await as("olivia").get("/api/invoices?overdue=true&asOf=2027-12-31&status=paid");
    expect(ids(res)).toEqual([]);
    expect(res.body.pages).toBe(0);

    res = await as("olivia").get("/api/invoices?dueFrom=2027-02-01&dueTo=2027-02-20");
    expect(ids(res)).toEqual(idsOf(a, b));
    res = await as("olivia").get("/api/invoices?dueTo=2027-01-31");
    expect(ids(res)).toEqual(idsOf(f, c));
    res = await as("olivia").get("/api/invoices?dueFrom=2027-02-20");
    expect(ids(res)).toEqual(idsOf(b, d));

    res = await as("olivia").get("/api/invoices?sort=totalCents&order=desc");
    expect(ids(res)).toEqual(idsOf(b, a, d, f, c));
    res = await as("olivia").get("/api/invoices?sort=totalCents");
    expect(ids(res)).toEqual(idsOf(c, a, d, f, b));
    res = await as("olivia").get("/api/invoices?order=desc");
    expect(ids(res)).toEqual(idsOf(d, b, a, c, f));

    const errors = [
      ["status=bogus", "status must be draft, sent, partial, paid or void"],
      ["sort=customer", "sort must be dueDate or totalCents"],
      ["order=up", "order must be asc or desc"],
      ["page=0", "page must be a positive integer"],
      ["pageSize=51", "pageSize must be an integer from 1 to 50"],
      ["overdue=yes", "overdue must be true or false"],
      ["asOf=2027-13-01", "asOf must be a date in YYYY-MM-DD format"],
      ["dueTo=soon", "dueTo must be a date in YYYY-MM-DD format"],
      ["dueFrom=2027-03-01&dueTo=2027-02-01", "dueFrom must not be after dueTo"],
    ];
    for (const [query, message] of errors) {
      res = await as("olivia").get(`/api/invoices?${query}`);
      expect(res.status).toBe(400);
      expect(res.body.error).toBe(message);
    }
  });

  test("invoice summary", async () => {
    await makeInvoice({ status: "sent", dueDate: "2027-04-05", totalCents: 10000 });
    await makeInvoice({ status: "sent", dueDate: "2027-03-31", totalCents: 4000 });
    await makeInvoice({ status: "partial", dueDate: "2027-03-20", totalCents: 6000, paidCents: 1000 });
    await makeInvoice({ status: "sent", dueDate: "2027-03-01", totalCents: 2000 });
    await makeInvoice({ status: "sent", dueDate: "2027-02-28", totalCents: 3000 });
    await makeInvoice({ status: "partial", dueDate: "2027-01-10", totalCents: 8000, paidCents: 3000 });
    await makeInvoice({ status: "paid", dueDate: "2027-02-01", totalCents: 7000, paidCents: 7000 });
    await makeInvoice({ status: "draft", dueDate: "2027-03-10", totalCents: 900 });
    await makeInvoice({ status: "void", dueDate: "2027-03-10", totalCents: 4000 });
    await makeInvoice({ owner: "pat", status: "sent", dueDate: "2027-01-01", totalCents: 9999 });

    let res = await as("olivia").get("/api/invoices/summary?asOf=2027-03-31");
    expect(res.status).toBe(200);
    expect(res.body.asOf).toBe("2027-03-31");
    expect(res.body.counts).toEqual({ draft: 1, sent: 4, partial: 2, paid: 1, void: 1 });
    expect(res.body.invoicedCents).toBe(40000);
    expect(res.body.collectedCents).toBe(11000);
    expect(res.body.outstandingCents).toBe(29000);
    expect(res.body.aging.current).toEqual({ count: 2, balanceCents: 14000 });
    expect(res.body.aging.days1to30).toEqual({ count: 2, balanceCents: 7000 });
    expect(res.body.aging.days31plus).toEqual({ count: 2, balanceCents: 8000 });

    res = await as("olivia").get("/api/invoices/summary?asOf=2027-02-28");
    expect(res.body.aging.current).toEqual({ count: 5, balanceCents: 24000 });
    expect(res.body.aging.days1to30).toEqual({ count: 0, balanceCents: 0 });
    expect(res.body.aging.days31plus).toEqual({ count: 1, balanceCents: 5000 });
    expect(res.body.outstandingCents).toBe(29000);

    res = await as("nobody").get("/api/invoices/summary?asOf=2027-03-31");
    expect(res.status).toBe(200);
    expect(res.body.counts).toEqual({ draft: 0, sent: 0, partial: 0, paid: 0, void: 0 });
    expect(res.body.outstandingCents).toBe(0);

    res = await as("olivia").get("/api/invoices/summary");
    expect(res.body.asOf).toBe(new Date().toISOString().slice(0, 10));

    res = await as("olivia").get("/api/invoices/summary?asOf=03-31-2027");
    expect(res.status).toBe(400);
    expect(res.body.error).toBe("asOf must be a date in YYYY-MM-DD format");
  });
});
