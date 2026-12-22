const express = require("express");
const { wrap } = require("../errors");
const { loadInvoice } = require("../middleware/invoices");
const invoices = require("../controllers/invoiceController");
const payments = require("../controllers/paymentController");
const summary = require("../controllers/summaryController");

const router = express.Router();

router.get("/summary", wrap(summary.show));
router.post("/", wrap(invoices.create));
router.get("/", wrap(invoices.list));
router.get("/:id", wrap(loadInvoice), invoices.show);
router.patch("/:id", wrap(loadInvoice), wrap(invoices.update));
router.post("/:id/send", wrap(loadInvoice), wrap(invoices.send));
router.post("/:id/void", wrap(loadInvoice), wrap(invoices.voidInvoice));
router.post("/:id/payments", wrap(loadInvoice), wrap(payments.create));

module.exports = router;
