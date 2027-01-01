#pragma once

#include <stdexcept>
#include <string>
#include <vector>

struct ParseError : std::runtime_error {
    using std::runtime_error::runtime_error;
};

struct Event {
    std::string id;
    int time = 0;  // minutes since 1970-01-01 00:00
    std::string plate;
    bool entering = false;
};

struct Permit {
    std::string plate;
    std::string holder;
    int valid_from = 0;  // days since 1970-01-01
    int valid_to = 0;    // days since 1970-01-01
};

struct Rules {
    int capacity = 100;
    int grace_minutes = 15;
    int rate_cents_per_hour = 300;
    int daily_cap_cents = 2000;
};

struct Decision {
    std::string event_id;
    std::string result;  // ENTERED, EXITED or REJECTED
    std::string reason;  // empty unless REJECTED
    int fee_cents = 0;   // fee charged when EXITED, otherwise 0
};

struct Visit {
    std::string plate;
    int entry = 0;  // minutes since 1970-01-01 00:00
    int exit = 0;   // minutes since 1970-01-01 00:00
    int fee_cents = 0;

    int minutes() const { return exit - entry; }
};

struct Outcome {
    std::vector<Decision> decisions;
    std::vector<Visit> visits;
    int peak_occupancy = 0;
};

struct DaySummary {
    int day = 0;  // days since 1970-01-01
    int visits = 0;
    int minutes = 0;
    int revenue_cents = 0;
};
