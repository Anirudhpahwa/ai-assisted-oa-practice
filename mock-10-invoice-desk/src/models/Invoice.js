const mongoose = require("mongoose");

const itemSchema = new mongoose.Schema(
  {
    description: { type: String, required: true },
    quantity: { type: Number, required: true },
    unitPriceCents: { type: Number, required: true },
  },
  { _id: false }
);

const paymentSchema = new mongoose.Schema({
  amountCents: { type: Number, required: true },
  method: { type: String, enum: ["card", "transfer", "cash"], required: true },
  recordedBy: { type: String, required: true },
  paidAt: { type: Date, default: Date.now },
});

const invoiceSchema = new mongoose.Schema(
  {
    owner: { type: String, required: true, index: true },
    customer: { type: String, required: true },
    items: { type: [itemSchema], default: [] },
    discountPercent: { type: Number, default: 0 },
    dueDate: { type: Date, required: true },
    status: {
      type: String,
      enum: ["draft", "sent", "partial", "paid", "void"],
      default: "draft",
    },
    subtotalCents: { type: Number, default: 0 },
    discountCents: { type: Number, default: 0 },
    taxCents: { type: Number, default: 0 },
    totalCents: { type: Number, default: 0 },
    paidCents: { type: Number, default: 0 },
    payments: { type: [paymentSchema], default: [] },
    sentAt: { type: Date, default: null },
    paidAt: { type: Date, default: null },
    voidedAt: { type: Date, default: null },
  },
  { timestamps: true }
);

module.exports = mongoose.model("Invoice", invoiceSchema);
