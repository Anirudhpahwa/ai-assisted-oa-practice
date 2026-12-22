/** Parses a strict YYYY-MM-DD string into a Date at 00:00 UTC, or returns null. */
function parseDay(raw) {
  if (typeof raw !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(raw)) return null;
  const date = new Date(`${raw}T00:00:00Z`);
  if (Number.isNaN(date.getTime()) || date.toISOString().slice(0, 10) !== raw) return null;
  return date;
}

function formatDay(date) {
  return date.toISOString().slice(0, 10);
}

/** Today's date (UTC) as a Date at 00:00 UTC. */
function today() {
  return parseDay(formatDay(new Date()));
}

module.exports = { parseDay, formatDay, today };
