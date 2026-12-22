const express = require("express");
const { actor } = require("./middleware/actor");
const { notFound, handleErrors } = require("./middleware/errors");
const invoiceRoutes = require("./routes/invoices");

const app = express();

app.use(express.json());
app.use("/api", actor);
app.use("/api/invoices", invoiceRoutes);
app.use(notFound);
app.use(handleErrors);

module.exports = app;
