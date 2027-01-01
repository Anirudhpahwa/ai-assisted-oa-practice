#include "parser.h"

#include <string>

#include "text.h"
#include "timeutil.h"

namespace {

struct Row {
    int line;
    std::vector<std::string> fields;
};

[[noreturn]] void fail(const std::string& kind, int line, const std::string& problem) {
    throw ParseError(kind + " line " + std::to_string(line) + ": " + problem);
}

std::vector<Row> read_rows(std::istream& in, const std::string& kind, std::size_t width) {
    std::vector<Row> rows;
    std::string text;
    int line = 0;
    while (std::getline(in, text)) {
        ++line;
        if (line == 1 || trim(text).empty()) {
            continue;
        }
        std::vector<std::string> fields = split_fields(text);
        if (fields.size() != width) {
            fail(kind, line, "expected " + std::to_string(width) + " fields");
        }
        rows.push_back({line, fields});
    }
    return rows;
}

std::string plate_field(const std::string& kind, const Row& row, std::size_t index) {
    std::string plate;
    if (!normalize_plate(row.fields[index], plate)) {
        fail(kind, row.line, "plate must be 2 to 8 letters or digits");
    }
    return plate;
}

int date_field(const std::string& kind, const Row& row, std::size_t index, const char* label) {
    int day = 0;
    if (!parse_date(row.fields[index], day)) {
        fail(kind, row.line, std::string(label) + " must be a real date formatted YYYY-MM-DD");
    }
    return day;
}

}  // namespace

std::vector<Event> parse_events(std::istream& in) {
    std::vector<Event> events;
    for (const Row& row : read_rows(in, "events", 4)) {
        Event event;
        event.id = row.fields[0];
        if (!parse_timestamp(row.fields[1], event.time)) {
            fail("events", row.line, "time must be formatted YYYY-MM-DD HH:MM on a real date");
        }
        event.plate = plate_field("events", row, 2);
        if (row.fields[3] != "IN" && row.fields[3] != "OUT") {
            fail("events", row.line, "kind must be IN or OUT");
        }
        event.entering = row.fields[3] == "IN";
        events.push_back(event);
    }
    return events;
}

std::vector<Permit> parse_permits(std::istream& in) {
    std::vector<Permit> permits;
    for (const Row& row : read_rows(in, "permits", 4)) {
        Permit permit;
        permit.plate = plate_field("permits", row, 0);
        permit.holder = row.fields[1];
        permit.valid_from = date_field("permits", row, 2, "valid_from");
        permit.valid_to = date_field("permits", row, 3, "valid_to");
        if (permit.valid_to < permit.valid_from) {
            fail("permits", row.line, "valid_to must not be before valid_from");
        }
        permits.push_back(permit);
    }
    return permits;
}

Rules parse_rules(std::istream& in) {
    Rules rules;
    std::string text;
    int line = 0;
    while (std::getline(in, text)) {
        ++line;
        std::string content = trim(text);
        if (content.empty() || content[0] == '#') {
            continue;
        }
        std::size_t equals = content.find('=');
        if (equals == std::string::npos) {
            fail("rules", line, "expected key=value");
        }
        std::string key = trim(content.substr(0, equals));
        int value = 0;
        if (!parse_count(trim(content.substr(equals + 1)), value)) {
            fail("rules", line, "value must be a whole number");
        }
        if (key == "capacity") {
            rules.capacity = value;
        } else if (key == "grace_minutes") {
            rules.grace_minutes = value;
        } else if (key == "rate_cents_per_hour") {
            rules.rate_cents_per_hour = value;
        } else if (key == "daily_cap_cents") {
            rules.daily_cap_cents = value;
        } else {
            fail("rules", line, "unknown key " + key);
        }
    }
    return rules;
}
