const { HttpError } = require("../errors");
const { parseDay, formatDay, today } = require("../validators/dates");
const { buildSummary } = require("../services/summary");

async function show(req, res) {
  const raw = req.query.asOf;
  const asOf = raw === undefined || raw === "" ? today() : parseDay(raw);
  if (!asOf) {
    throw new HttpError(400, "asOf must be a date in YYYY-MM-DD format");
  }
  const summary = await buildSummary(req.userId, asOf);
  res.json({ asOf: formatDay(asOf), ...summary });
}

module.exports = { show };
