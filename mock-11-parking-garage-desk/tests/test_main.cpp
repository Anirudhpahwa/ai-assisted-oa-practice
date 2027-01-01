#include <functional>
#include <iostream>
#include <sstream>
#include <string>
#include <vector>

#include "engine.h"
#include "fee.h"
#include "model.h"
#include "parser.h"
#include "report.h"
#include "timeutil.h"

struct Failure {
    std::string message;
};

template <typename A, typename B>
void expect_eq(const A& actual, const B& expected, int line) {
    if (!(actual == expected)) {
        std::ostringstream out;
        out << "line " << line << ": got [" << actual << "] expected [" << expected << "]";
        throw Failure{out.str()};
    }
}

#define EXPECT_EQ(actual, expected) expect_eq((actual), (expected), __LINE__)

template <typename Fn>
void expect_parse_error(Fn fn, const std::string& message, int line) {
    try {
        fn();
    } catch (const ParseError& error) {
        std::string actual = error.what();
        if (actual != message) {
            throw Failure{"line " + std::to_string(line) + ": got error [" + actual + "] expected [" + message + "]"};
        }
        return;
    }
    throw Failure{"line " + std::to_string(line) + ": expected a ParseError [" + message + "]"};
}

#define EXPECT_PARSE_ERROR(call, message) expect_parse_error([&] { call; }, (message), __LINE__)

namespace {

const int kMarch1 = 20878;  // 2027-03-01

int at(int day_offset, int hours, int minutes = 0) {
    return (kMarch1 + day_offset) * 1440 + hours * 60 + minutes;
}

Event make_event(const std::string& id, int time, const std::string& plate, bool entering) {
    Event event;
    event.id = id;
    event.time = time;
    event.plate = plate;
    event.entering = entering;
    return event;
}

Permit make_permit(const std::string& plate, int first_day_offset, int last_day_offset) {
    Permit permit;
    permit.plate = plate;
    permit.holder = "Holder " + plate;
    permit.valid_from = kMarch1 + first_day_offset;
    permit.valid_to = kMarch1 + last_day_offset;
    return permit;
}

Visit make_visit(const std::string& plate, int entry, int exit, int fee) {
    Visit visit;
    visit.plate = plate;
    visit.entry = entry;
    visit.exit = exit;
    visit.fee_cents = fee;
    return visit;
}

// Fee charged when `plate` enters at `entry` and leaves at `exit`.
int fee_for_stay(int entry, int exit, const std::string& plate = "CAR1",
                 const std::vector<Permit>& permits = {}) {
    std::vector<Event> events = {make_event("in", entry, plate, true), make_event("out", exit, plate, false)};
    Outcome outcome = process(events, permits, Rules());
    return outcome.decisions.at(1).fee_cents;
}

std::string verdict(const Decision& decision) {
    return decision.result == "REJECTED" ? "REJECTED " + decision.reason : decision.result;
}

void test_parse_inputs() {
    std::istringstream events_in(
        "event_id,time,plate,kind\r\n"
        "e1, 2027-03-01 08:00 , ab 12-cd ,IN\r\n"
        "\r\n"
        "e2,2027-03-01 09:30,X9,OUT\r\n");
    std::vector<Event> events = parse_events(events_in);
    EXPECT_EQ(events.size(), 2u);
    EXPECT_EQ(events[0].id, "e1");
    EXPECT_EQ(events[0].time, at(0, 8));
    EXPECT_EQ(events[0].plate, "AB12CD");
    EXPECT_EQ(events[0].entering, true);
    EXPECT_EQ(events[1].plate, "X9");
    EXPECT_EQ(events[1].time, at(0, 9, 30));
    EXPECT_EQ(events[1].entering, false);

    std::istringstream permits_in(
        "plate,holder,valid_from,valid_to\n"
        "  ab-12 , Dana Reyes , 2027-03-01 , 2027-03-31 \n");
    std::vector<Permit> permits = parse_permits(permits_in);
    EXPECT_EQ(permits.size(), 1u);
    EXPECT_EQ(permits[0].plate, "AB12");
    EXPECT_EQ(permits[0].holder, "Dana Reyes");
    EXPECT_EQ(permits[0].valid_from, kMarch1);
    EXPECT_EQ(permits[0].valid_to, kMarch1 + 30);

    std::istringstream rules_in("# garage\r\ncapacity = 40\r\ngrace_minutes=10\r\n\r\nrate_cents_per_hour=250\r\ndaily_cap_cents=1500\r\n");
    Rules rules = parse_rules(rules_in);
    EXPECT_EQ(rules.capacity, 40);
    EXPECT_EQ(rules.grace_minutes, 10);
    EXPECT_EQ(rules.rate_cents_per_hour, 250);
    EXPECT_EQ(rules.daily_cap_cents, 1500);
    std::istringstream empty_rules("");
    rules = parse_rules(empty_rules);
    EXPECT_EQ(rules.capacity, 100);
    EXPECT_EQ(rules.grace_minutes, 15);
    EXPECT_EQ(rules.rate_cents_per_hour, 300);
    EXPECT_EQ(rules.daily_cap_cents, 2000);

    int days = 0;
    EXPECT_EQ(parse_date("2027-03-01", days), true);
    EXPECT_EQ(days, kMarch1);
    EXPECT_EQ(parse_date("2028-02-29", days), true);
    EXPECT_EQ(days, kMarch1 + 365);
    EXPECT_EQ(parse_date("2000-02-29", days), true);
    EXPECT_EQ(parse_date("2100-02-29", days), false);
    EXPECT_EQ(parse_date("2027-02-29", days), false);
    EXPECT_EQ(parse_date("2027-04-31", days), false);
    EXPECT_EQ(parse_date("2027-13-01", days), false);
    EXPECT_EQ(parse_date("2027-4-01", days), false);
    EXPECT_EQ(parse_date("2027-03-01x", days), false);

    int minutes = 0;
    EXPECT_EQ(parse_timestamp("2027-03-01 08:00", minutes), true);
    EXPECT_EQ(minutes, at(0, 8));
    EXPECT_EQ(parse_timestamp("2027-03-01 23:59", minutes), true);
    EXPECT_EQ(minutes, at(0, 23, 59));
    EXPECT_EQ(parse_timestamp("2027-03-01 24:00", minutes), false);
    EXPECT_EQ(parse_timestamp("2027-03-01 08:60", minutes), false);
    EXPECT_EQ(parse_timestamp("2027-03-01T08:00", minutes), false);
    EXPECT_EQ(parse_timestamp("2027-03-01  08:00", minutes), false);
    EXPECT_EQ(parse_timestamp("2100-02-29 08:00", minutes), false);
    EXPECT_EQ(format_day(kMarch1), "2027-03-01");
    EXPECT_EQ(format_day(kMarch1 + 365), "2028-02-29");
    EXPECT_EQ(day_of(at(3, 23, 59)), kMarch1 + 3);

    std::istringstream short_row("event_id,time,plate,kind\ne1,2027-03-01 08:00,AB12\n");
    EXPECT_PARSE_ERROR(parse_events(short_row), "events line 2: expected 4 fields");
    std::istringstream bad_time("event_id,time,plate,kind\ne1,2027-02-30 08:00,AB12,IN\n");
    EXPECT_PARSE_ERROR(parse_events(bad_time), "events line 2: time must be formatted YYYY-MM-DD HH:MM on a real date");
    std::istringstream bad_plate("event_id,time,plate,kind\ne1,2027-03-01 08:00,AB12,IN\ne2,2027-03-01 08:00,A,IN\n");
    EXPECT_PARSE_ERROR(parse_events(bad_plate), "events line 3: plate must be 2 to 8 letters or digits");
    std::istringstream long_plate("event_id,time,plate,kind\ne1,2027-03-01 08:00,ABCDE-FGHI,IN\n");
    EXPECT_PARSE_ERROR(parse_events(long_plate), "events line 2: plate must be 2 to 8 letters or digits");
    std::istringstream odd_plate("event_id,time,plate,kind\ne1,2027-03-01 08:00,AB#12,IN\n");
    EXPECT_PARSE_ERROR(parse_events(odd_plate), "events line 2: plate must be 2 to 8 letters or digits");
    std::istringstream bad_kind("event_id,time,plate,kind\ne1,2027-03-01 08:00,AB12,in\n");
    EXPECT_PARSE_ERROR(parse_events(bad_kind), "events line 2: kind must be IN or OUT");
    std::istringstream bad_from("plate,holder,valid_from,valid_to\nAB12,Dana,2027-02-30,2027-03-31\n");
    EXPECT_PARSE_ERROR(parse_permits(bad_from), "permits line 2: valid_from must be a real date formatted YYYY-MM-DD");
    std::istringstream reversed("plate,holder,valid_from,valid_to\nAB12,Dana,2027-03-31,2027-03-01\n");
    EXPECT_PARSE_ERROR(parse_permits(reversed), "permits line 2: valid_to must not be before valid_from");
    std::istringstream unknown_key("# c\ncolour=5\n");
    EXPECT_PARSE_ERROR(parse_rules(unknown_key), "rules line 2: unknown key colour");
    std::istringstream bad_value("capacity=ten\n");
    EXPECT_PARSE_ERROR(parse_rules(bad_value), "rules line 1: value must be a whole number");
    std::istringstream no_equals("capacity\n");
    EXPECT_PARSE_ERROR(parse_rules(no_equals), "rules line 1: expected key=value");
}

void test_fee_calculation() {
    EXPECT_EQ(block_fee(1, 300), 300);
    EXPECT_EQ(block_fee(59, 300), 300);
    EXPECT_EQ(block_fee(60, 300), 300);
    EXPECT_EQ(block_fee(61, 300), 600);
    EXPECT_EQ(block_fee(120, 300), 600);
    EXPECT_EQ(block_fee(121, 300), 900);
    EXPECT_EQ(block_fee(1440, 300), 7200);
    EXPECT_EQ(block_fee(1, 250), 250);

    EXPECT_EQ(stay_fee(0, 300, 2000), 0);
    EXPECT_EQ(stay_fee(30, 300, 2000), 300);
    EXPECT_EQ(stay_fee(90, 300, 2000), 600);
    EXPECT_EQ(stay_fee(360, 300, 2000), 1800);
    EXPECT_EQ(stay_fee(399, 300, 2000), 2000);
    EXPECT_EQ(stay_fee(480, 300, 2000), 2000);
    EXPECT_EQ(stay_fee(1440, 300, 2000), 2000);
    EXPECT_EQ(stay_fee(1440, 300, 9000), 7200);
    EXPECT_EQ(stay_fee(1441, 300, 2000), 2300);
    EXPECT_EQ(stay_fee(1500, 300, 2000), 2300);
    EXPECT_EQ(stay_fee(2880, 300, 2000), 4000);
    EXPECT_EQ(stay_fee(2881, 300, 2000), 4300);
    EXPECT_EQ(stay_fee(3000, 300, 2000), 4600);
    EXPECT_EQ(stay_fee(100, 300, 0), 0);
}

void test_visit_pricing() {
    // Grace period: up to and including 15 minutes is free.
    EXPECT_EQ(fee_for_stay(at(0, 8), at(0, 8, 1)), 0);
    EXPECT_EQ(fee_for_stay(at(0, 8), at(0, 8, 15)), 0);
    EXPECT_EQ(fee_for_stay(at(0, 8), at(0, 8, 16)), 300);

    // Started hours, and the daily cap.
    EXPECT_EQ(fee_for_stay(at(0, 8), at(0, 9)), 300);
    EXPECT_EQ(fee_for_stay(at(0, 8), at(0, 9, 1)), 600);
    EXPECT_EQ(fee_for_stay(at(0, 8), at(0, 16)), 2000);
    EXPECT_EQ(fee_for_stay(at(0, 9), at(1, 10)), 2300);
    EXPECT_EQ(fee_for_stay(at(0, 9), at(2, 9)), 4000);

    // A permit covers the entry date, both ends included.
    std::vector<Permit> permits = {make_permit("PERM1", 0, 30), make_permit("EDGE", 4, 4)};
    EXPECT_EQ(fee_for_stay(at(0, 8), at(3, 8), "PERM1", permits), 0);
    EXPECT_EQ(fee_for_stay(at(4, 0), at(4, 2), "EDGE", permits), 0);
    EXPECT_EQ(fee_for_stay(at(4, 23), at(5, 2), "EDGE", permits), 0);
    EXPECT_EQ(fee_for_stay(at(3, 23), at(4, 2), "EDGE", permits), 900);
    EXPECT_EQ(fee_for_stay(at(5, 10), at(5, 12), "EDGE", permits), 600);
    EXPECT_EQ(fee_for_stay(at(0, 8), at(0, 10), "OTHER", permits), 600);
    EXPECT_EQ(fee_for_stay(at(31, 8), at(31, 10), "PERM1", permits), 600);
}

void test_entry_and_exit_rules() {
    Rules rules;
    rules.capacity = 2;
    // e7 is listed before e6 but happens at the same minute.
    std::vector<Event> events = {
        make_event("e1", at(0, 8), "A1", true),
        make_event("e2", at(0, 8, 10), "B2", true),
        make_event("e3", at(0, 8, 20), "C3", true),
        make_event("e4", at(0, 8, 30), "A1", true),
        make_event("e5", at(0, 9), "D4", false),
        make_event("e7", at(0, 9, 30), "C3", true),
        make_event("e6", at(0, 9, 30), "A1", false),
        make_event("e8", at(0, 10), "B2", false),
        make_event("e9", at(0, 10, 5), "A1", true),
    };
    Outcome outcome = process(events, {}, rules);
    EXPECT_EQ(outcome.decisions.size(), 9u);
    const char* expected_ids[] = {"e1", "e2", "e3", "e4", "e5", "e6", "e7", "e8", "e9"};
    const char* expected_verdicts[] = {"ENTERED",
                                       "ENTERED",
                                       "REJECTED garage full",
                                       "REJECTED already inside",
                                       "REJECTED not inside",
                                       "EXITED",
                                       "ENTERED",
                                       "EXITED",
                                       "ENTERED"};
    for (int i = 0; i < 9; ++i) {
        EXPECT_EQ(outcome.decisions[i].event_id, expected_ids[i]);
        EXPECT_EQ(verdict(outcome.decisions[i]), expected_verdicts[i]);
    }
    EXPECT_EQ(outcome.decisions[2].fee_cents, 0);
    EXPECT_EQ(outcome.peak_occupancy, 2);
    EXPECT_EQ(outcome.visits.size(), 2u);
    EXPECT_EQ(outcome.visits[0].plate, "A1");
    EXPECT_EQ(outcome.visits[0].entry, at(0, 8));
    EXPECT_EQ(outcome.visits[0].exit, at(0, 9, 30));
    EXPECT_EQ(outcome.visits[1].plate, "B2");

    // Events are handled in time order, whatever the order in the file.
    std::vector<Event> shuffled = {
        make_event("out", at(1, 10), "X1", false),
        make_event("in", at(1, 9), "X1", true),
    };
    outcome = process(shuffled, {}, Rules());
    EXPECT_EQ(outcome.decisions[0].event_id, "in");
    EXPECT_EQ(verdict(outcome.decisions[0]), "ENTERED");
    EXPECT_EQ(verdict(outcome.decisions[1]), "EXITED");

    // Equal times otherwise keep their file order.
    Rules tiny;
    tiny.capacity = 1;
    std::vector<Event> tie = {
        make_event("first", at(0, 12), "P1", true),
        make_event("second", at(0, 12), "P2", true),
    };
    outcome = process(tie, {}, tiny);
    EXPECT_EQ(verdict(outcome.decisions[0]), "ENTERED");
    EXPECT_EQ(verdict(outcome.decisions[1]), "REJECTED garage full");

    Rules closed;
    closed.capacity = 0;
    outcome = process({make_event("only", at(0, 12), "P1", true)}, {}, closed);
    EXPECT_EQ(verdict(outcome.decisions[0]), "REJECTED garage full");
    EXPECT_EQ(outcome.peak_occupancy, 0);
}

void test_daily_summary() {
    std::vector<Visit> visits = {
        make_visit("A1", at(0, 22), at(1, 1), 900),
        make_visit("B2", at(1, 8), at(1, 9), 300),
        make_visit("C3", at(1, 8), at(3, 8), 4000),
        make_visit("D4", at(3, 7), at(3, 7, 10), 0),
    };
    std::vector<DaySummary> summaries = summarize(visits);
    EXPECT_EQ(summaries.size(), 2u);
    EXPECT_EQ(summaries[0].day, kMarch1 + 1);
    EXPECT_EQ(summaries[0].visits, 2);
    EXPECT_EQ(summaries[0].minutes, 240);
    EXPECT_EQ(summaries[0].revenue_cents, 1200);
    EXPECT_EQ(summaries[1].day, kMarch1 + 3);
    EXPECT_EQ(summaries[1].visits, 2);
    EXPECT_EQ(summaries[1].minutes, 2890);
    EXPECT_EQ(summaries[1].revenue_cents, 4000);
    EXPECT_EQ(summarize({}).size(), 0u);

    EXPECT_EQ(format_summary(summaries),
              std::string("date,visits,minutes,revenue_cents\n"
                          "2027-03-02,2,240,1200\n"
                          "2027-03-04,2,2890,4000\n"));
    EXPECT_EQ(format_summary({}), std::string("date,visits,minutes,revenue_cents\n"));

    Decision entered;
    entered.event_id = "e1";
    entered.result = "ENTERED";
    Decision exited;
    exited.event_id = "e2";
    exited.result = "EXITED";
    exited.fee_cents = 600;
    Decision refused;
    refused.event_id = "e3";
    refused.result = "REJECTED";
    refused.reason = "garage full";
    EXPECT_EQ(format_results({entered, exited, refused}),
              std::string("event_id,result,reason,fee_cents\n"
                          "e1,ENTERED,,0\n"
                          "e2,EXITED,,600\n"
                          "e3,REJECTED,garage full,0\n"));
}

void test_end_to_end() {
    std::istringstream rules_in("capacity=2\r\ngrace_minutes=10\r\nrate_cents_per_hour=400\r\ndaily_cap_cents=2500\r\n");
    std::istringstream permits_in("plate,holder,valid_from,valid_to\r\nperm-01,Dana Reyes,2027-03-01,2027-03-01\r\n");
    std::istringstream events_in(
        "event_id,time,plate,kind\r\n"
        "t1,2027-03-01 08:00,ab 12 cd,IN\r\n"
        "t2,2027-03-01 08:05,perm-01,IN\r\n"
        "t3,2027-03-01 08:10,zz99,IN\r\n"
        "t4,2027-03-01 08:08,AB12CD,IN\r\n"
        "t6,2027-03-01 09:05,zz99,IN\r\n"
        "t5,2027-03-01 09:05,ab12cd,OUT\r\n"
        "t7,2027-03-02 07:00,PERM01,OUT\r\n"
        "t8,2027-03-02 07:10,ZZ99,OUT\r\n"
        "t9,2027-03-02 07:20,ZZ99,OUT\r\n"
        "t10,2027-03-02 08:00,QQ7,IN\r\n"
        "t11,2027-03-02 08:10,QQ7,OUT\r\n"
        "t12,2027-03-02 09:00,QQ7,IN\r\n"
        "t13,2027-03-03 10:00,QQ7,OUT\r\n");
    Rules rules = parse_rules(rules_in);
    std::vector<Permit> permits = parse_permits(permits_in);
    std::vector<Event> events = parse_events(events_in);
    Outcome outcome = process(events, permits, rules);

    EXPECT_EQ(format_results(outcome.decisions),
              std::string("event_id,result,reason,fee_cents\n"
                          "t1,ENTERED,,0\n"
                          "t2,ENTERED,,0\n"
                          "t4,REJECTED,already inside,0\n"
                          "t3,REJECTED,garage full,0\n"
                          "t5,EXITED,,800\n"
                          "t6,ENTERED,,0\n"
                          "t7,EXITED,,0\n"
                          "t8,EXITED,,2500\n"
                          "t9,REJECTED,not inside,0\n"
                          "t10,ENTERED,,0\n"
                          "t11,EXITED,,0\n"
                          "t12,ENTERED,,0\n"
                          "t13,EXITED,,2900\n"));
    EXPECT_EQ(outcome.peak_occupancy, 2);
    EXPECT_EQ(format_summary(summarize(outcome.visits)),
              std::string("date,visits,minutes,revenue_cents\n"
                          "2027-03-01,1,65,800\n"
                          "2027-03-02,3,2710,2500\n"
                          "2027-03-03,1,1500,2900\n"));
}

}  // namespace

int main() {
    struct Case {
        const char* name;
        std::function<void()> run;
    };
    std::vector<Case> cases = {
        {"test_parse_inputs", test_parse_inputs},
        {"test_fee_calculation", test_fee_calculation},
        {"test_visit_pricing", test_visit_pricing},
        {"test_entry_and_exit_rules", test_entry_and_exit_rules},
        {"test_daily_summary", test_daily_summary},
        {"test_end_to_end", test_end_to_end},
    };
    int failed = 0;
    int passed = 0;
    for (const Case& test_case : cases) {
        try {
            test_case.run();
            std::cout << "PASSED " << test_case.name << "\n";
            ++passed;
        } catch (const Failure& failure) {
            std::cout << "FAILED " << test_case.name << ": " << failure.message << "\n";
            ++failed;
        } catch (const std::exception& error) {
            std::cout << "FAILED " << test_case.name << ": unexpected error " << error.what() << "\n";
            ++failed;
        }
    }
    std::cout << failed << " failed, " << passed << " passed\n";
    return failed == 0 ? 0 : 1;
}
