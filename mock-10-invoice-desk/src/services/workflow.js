const TRANSITIONS = {
  draft: ["sent", "void"],
  sent: ["partial", "paid", "void"],
  partial: ["paid", "void"],
  paid: [],
  void: [],
};

/** Statuses in which an invoice still has money to collect. */
const OPEN_STATUSES = ["sent", "partial"];

function canMove(from, to) {
  return (TRANSITIONS[from] || []).includes(to);
}

module.exports = { OPEN_STATUSES, canMove };
