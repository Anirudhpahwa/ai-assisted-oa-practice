const mongoose = require("mongoose");
const request = require("supertest");
const { MongoMemoryServer } = require("mongodb-memory-server");
const app = require("../src/app");
const Invoice = require("../src/models/Invoice");

let mongod;

async function connect() {
  mongod = await MongoMemoryServer.create();
  await mongoose.connect(mongod.getUri());
}

async function reset() {
  await Promise.all(Object.values(mongoose.connection.collections).map((c) => c.deleteMany({})));
}

async function disconnect() {
  await mongoose.disconnect();
  await mongod.stop();
}

/** Returns get/post/patch helpers that send the given user in X-User-Id. */
function as(user) {
  const send = (method) => (path) => {
    const req = request(app)[method](path);
    return user === null ? req : req.set("X-User-Id", user);
  };
  return { get: send("get"), post: send("post"), patch: send("patch") };
}

/** Creates an invoice directly, with one line item that equals the total. */
function makeInvoice({
  owner = "olivia",
  customer = "Northwind Traders",
  status = "sent",
  dueDate = "2027-03-01",
  totalCents = 10000,
  paidCents = 0,
} = {}) {
  return Invoice.create({
    owner,
    customer,
    status,
    dueDate: new Date(`${dueDate}T00:00:00Z`),
    items: [{ description: "Consulting", quantity: 1, unitPriceCents: totalCents }],
    subtotalCents: totalCents,
    totalCents,
    paidCents,
  });
}

module.exports = { connect, reset, disconnect, as, makeInvoice, Invoice };
