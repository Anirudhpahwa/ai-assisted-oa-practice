#include "report.h"

#include <map>

#include "timeutil.h"

std::vector<DaySummary> summarize(const std::vector<Visit>& visits) {
    std::map<int, DaySummary> by_day;
    for (const Visit& visit : visits) {
        int day = day_of(visit.entry);
        DaySummary& summary = by_day[day];
        summary.day = day;
        summary.visits += 1;
        summary.minutes += visit.minutes();
        summary.revenue_cents += visit.fee_cents;
    }
    std::vector<DaySummary> summaries;
    for (const auto& entry : by_day) {
        summaries.push_back(entry.second);
    }
    return summaries;
}

std::string format_results(const std::vector<Decision>& decisions) {
    std::string out = "event_id,result,reason,fee_cents\n";
    for (const Decision& decision : decisions) {
        out += decision.event_id + "," + decision.result + "," + decision.reason + "," +
               std::to_string(decision.fee_cents) + "\n";
    }
    return out;
}

std::string format_summary(const std::vector<DaySummary>& summaries) {
    std::string out = "date,visits,minutes,revenue_cents\n";
    for (const DaySummary& summary : summaries) {
        out += format_day(summary.day) + "," + std::to_string(summary.visits) + "," +
               std::to_string(summary.minutes) + "," + std::to_string(summary.revenue_cents) + "\n";
    }
    return out;
}
