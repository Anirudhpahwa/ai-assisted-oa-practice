const DAY_MS = 24 * 60 * 60 * 1000;

/** Whole days between the due date and the report date; positive when past due. */
function daysOverdue(dueDate, asOf) {
  return Math.round((asOf.getTime() - dueDate.getTime()) / DAY_MS);
}

function bucketFor(days) {
  if (days <= 0) return "current";
  if (days < 30) return "days1to30";
  return "days31plus";
}

function emptyBuckets() {
  return {
    current: { count: 0, balanceCents: 0 },
    days1to30: { count: 0, balanceCents: 0 },
    days31plus: { count: 0, balanceCents: 0 },
  };
}

module.exports = { daysOverdue, bucketFor, emptyBuckets };
