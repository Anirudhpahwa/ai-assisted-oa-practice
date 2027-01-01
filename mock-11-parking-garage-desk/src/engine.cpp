#include "engine.h"

#include <algorithm>
#include <map>

#include "fee.h"
#include "timeutil.h"

namespace {

bool comes_first(const Event& a, const Event& b) {
    if (a.time != b.time) {
        return a.time < b.time;
    }
    return a.entering && !b.entering;
}

bool has_permit(const std::vector<Permit>& permits, const std::string& plate, int day) {
    for (const Permit& permit : permits) {
        if (permit.plate == plate && day >= permit.valid_from && day <= permit.valid_to) {
            return true;
        }
    }
    return false;
}

int visit_fee(const Visit& visit, const std::vector<Permit>& permits, const Rules& rules) {
    if (has_permit(permits, visit.plate, day_of(visit.exit))) {
        return 0;
    }
    if (visit.minutes() < rules.grace_minutes) {
        return 0;
    }
    return stay_fee(visit.minutes(), rules.rate_cents_per_hour, rules.daily_cap_cents);
}

Decision rejected(const Event& event, const std::string& reason) {
    Decision decision;
    decision.event_id = event.id;
    decision.result = "REJECTED";
    decision.reason = reason;
    return decision;
}

}  // namespace

Outcome process(const std::vector<Event>& events, const std::vector<Permit>& permits, const Rules& rules) {
    std::vector<Event> ordered = events;
    std::stable_sort(ordered.begin(), ordered.end(), comes_first);

    Outcome outcome;
    std::map<std::string, int> inside;  // plate -> entry time
    for (const Event& event : ordered) {
        if (event.entering) {
            if (inside.count(event.plate) > 0) {
                outcome.decisions.push_back(rejected(event, "already inside"));
            } else if (static_cast<int>(inside.size()) >= rules.capacity) {
                outcome.decisions.push_back(rejected(event, "garage full"));
            } else {
                inside[event.plate] = event.time;
                outcome.peak_occupancy = std::max(outcome.peak_occupancy, static_cast<int>(inside.size()));
                Decision decision;
                decision.event_id = event.id;
                decision.result = "ENTERED";
                outcome.decisions.push_back(decision);
            }
            continue;
        }
        auto found = inside.find(event.plate);
        if (found == inside.end()) {
            outcome.decisions.push_back(rejected(event, "not inside"));
            continue;
        }
        Visit visit;
        visit.plate = event.plate;
        visit.entry = found->second;
        visit.exit = event.time;
        visit.fee_cents = visit_fee(visit, permits, rules);
        inside.erase(found);
        outcome.visits.push_back(visit);
        Decision decision;
        decision.event_id = event.id;
        decision.result = "EXITED";
        decision.fee_cents = visit.fee_cents;
        outcome.decisions.push_back(decision);
    }
    return outcome;
}
