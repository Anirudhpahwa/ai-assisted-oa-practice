const { formatDay } = require("./validators/dates");

function iso(date) {
  return date ? date.toISOString() : null;
}

function serializePayment(payment) {
  return {
    id: String(payment._id),
    amountCents: payment.amountCents,
    method: payment.method,
    recordedBy: payment.recordedBy,
    paidAt: iso(payment.paidAt),
  };
}

function serializeInvoice(invoice) {
  return {
    id: String(invoice._id),
    customer: invoice.customer,
    items: invoice.items.map((item) => ({
      description: item.description,
      quantity: item.quantity,
      unitPriceCents: item.unitPriceCents,
    })),
    discountPercent: invoice.discountPercent,
    status: invoice.status,
    dueDate: formatDay(invoice.dueDate),
    subtotalCents: invoice.subtotalCents,
    discountCents: invoice.discountCents,
    taxCents: invoice.taxCents,
    totalCents: invoice.totalCents,
    paidCents: invoice.paidCents,
    balanceCents: invoice.totalCents - invoice.paidCents,
    payments: invoice.payments.map(serializePayment),
    sentAt: iso(invoice.sentAt),
    paidAt: iso(invoice.paidAt),
    voidedAt: iso(invoice.voidedAt),
    createdAt: iso(invoice.createdAt),
  };
}

function serializePage(items, total, params) {
  return {
    items,
    page: params.page,
    pageSize: params.pageSize,
    total,
    pages: Math.floor(total / params.pageSize),
  };
}

module.exports = { serializeInvoice, serializePayment, serializePage };
