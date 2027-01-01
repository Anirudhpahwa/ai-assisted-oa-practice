# Parking Garage Desk (C++17)

A small command-line tool for a public parking garage. The gate records cars entering and leaving. The tool reads the gate log, the monthly permits and a few house rules, decides every gate event in order, works out the fee for every completed visit, and writes a results file and a per-day summary.

The code lives in `src/`, the tests in `tests/`. The tests call the functions described below directly, so the whole program is covered by them.

## Input files

All files are plain text. Lines end with `\n` or `\r\n`. The two `.csv` files share these rules:

- The first line is a header and is always skipped. Blank lines are skipped.
- Fields are separated by commas, and each field has its leading and trailing whitespace removed.
- A row with the wrong number of fields is an error, and so is a field that does not match its format.
- Errors are reported by throwing `ParseError`. Its message is exactly `<kind> line <n>: <problem>`, where `<kind>` is `events`, `permits` or `rules`, and `<n>` is the line number in the file (the header is line 1).

**Plates.** A plate is written with any mix of upper and lower case letters and may contain spaces and hyphens, for example `ab-12 cd`. Spaces and hyphens are removed and letters are turned to upper case, giving `AB12CD`. What remains must be 2 to 8 letters or digits, otherwise the error is `plate must be 2 to 8 letters or digits`. Everywhere else in the program a plate is the cleaned-up form.

**events.csv**: `event_id,time,plate,kind`

- `time` is `YYYY-MM-DD HH:MM` (one space, 24-hour clock) on a real calendar date, year 1970 or later. Otherwise the error is `time must be formatted YYYY-MM-DD HH:MM on a real date`.
- `kind` is exactly `IN` or `OUT`, otherwise `kind must be IN or OUT`.
- Problems are checked in the order time, plate, kind. A wrong number of fields is `expected 4 fields`.
- An event becomes `Event`: `time` is the number of minutes since 1970-01-01 00:00, `entering` is true for `IN`.

**permits.csv**: `plate,holder,valid_from,valid_to`

- `valid_from` and `valid_to` are `YYYY-MM-DD` real dates, otherwise `valid_from must be a real date formatted YYYY-MM-DD` (or `valid_to ...`). `valid_to` must not be before `valid_from`, otherwise `valid_to must not be before valid_from`. Both dates are part of the permit. They are stored as days since 1970-01-01.

**rules.cfg**: one `key=value` per line.

- Blank lines and lines starting with `#` are skipped. The key and the value are trimmed. The value is a whole number of 0 or more, otherwise `value must be a whole number`. A line without `=` is `expected key=value`. Any other key is `unknown key <key>`.
- Keys, with defaults: `capacity` (100), `grace_minutes` (15), `rate_cents_per_hour` (300), `daily_cap_cents` (2000).

## Processing the gate log

`process(events, permits, rules)` returns an `Outcome`: one `Decision` per event, one `Visit` per completed stay, and the peak occupancy.

**Order.** Events are handled in order of `time`. Events with the same `time` are handled exits (`OUT`) first, then entries (`IN`); events that still tie keep the order they have in the file. The decisions are listed in the order the events were handled.

**Entry.** A car is inside from a successful `IN` until its `OUT`.

- If the plate is already inside, the event is `REJECTED` with reason `already inside`.
- Otherwise, if the number of cars inside is already `capacity` or more, it is `REJECTED` with reason `garage full`. Capacity is checked after the first rule.
- Otherwise the result is `ENTERED`.

**Exit.**

- If the plate is not inside, the event is `REJECTED` with reason `not inside`.
- Otherwise the result is `EXITED`, a `Visit` is recorded (entry time, exit time, fee) and `fee_cents` of the decision is the fee.

`reason` is empty unless the result is `REJECTED`, and `fee_cents` is 0 unless the result is `EXITED`. `peak_occupancy` is the largest number of cars inside at any moment, counted after each `ENTERED` event (0 when nobody entered).

## Fees

The length of a stay is the exit time minus the entry time, in minutes.

1. **Permit.** If any permit for the plate has the entry date between `valid_from` and `valid_to` (both included), the fee is 0. Only the entry date matters, not the exit date.
2. **Grace period.** Otherwise, a stay of `grace_minutes` or less is free.
3. **Tariff.** Otherwise the stay is cut into blocks of 24 hours (1440 minutes) counted from the entry time; the last block may be shorter. Each block costs `rate_cents_per_hour` for every hour it has started (so 1 to 60 minutes cost one hour, 61 to 120 minutes cost two hours), but never more than `daily_cap_cents`. The fee is the sum over the blocks.

For example, with the default rules a 25-hour stay costs 2000 (the first 24 hours, capped) plus 300 (one more started hour), so 2300.

`block_fee(minutes, rate_cents_per_hour)` is the price of one block before the cap, and `stay_fee(minutes, rate_cents_per_hour, daily_cap_cents)` is the price of a whole stay (steps 3 above). Both are in `src/fee.h`.

## Output

`summarize(visits)` returns one `DaySummary` for every calendar date on which at least one visit ended, ordered by date, oldest first. A visit belongs to the date of its exit time. `visits` is the number of visits, `minutes` the sum of their stay lengths and `revenue_cents` the sum of their fees. `day` is days since 1970-01-01.

`format_results(decisions)` returns text with the header `event_id,result,reason,fee_cents` and one line per decision, for example `t5,EXITED,,800` or `t3,REJECTED,garage full,0`.

`format_summary(summaries)` returns text with the header `date,visits,minutes,revenue_cents` and one line per summary, with the date as `YYYY-MM-DD`. Every line, including the header, ends with `\n`.

## Running the tests

You need `g++` with C++17 support on your PATH. From the project root:

```
test.bat        (Windows)
./test.sh       (macOS / Linux)
```

The script builds and runs the tests. There is also `run.bat` / `run.sh`, which runs the program on the sample files in `data/sample` and writes the results to `out/`.
