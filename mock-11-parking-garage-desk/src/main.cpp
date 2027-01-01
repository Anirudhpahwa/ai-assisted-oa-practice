#include <fstream>
#include <iostream>
#include <string>

#include "engine.h"
#include "parser.h"
#include "report.h"

namespace {

std::ifstream open_input(const std::string& dir, const std::string& name) {
    std::ifstream in(dir + "/" + name);
    if (!in) {
        throw std::runtime_error("cannot open " + dir + "/" + name);
    }
    return in;
}

}  // namespace

int main(int argc, char** argv) {
    if (argc != 3) {
        std::cerr << "usage: garage <input_dir> <output_dir>\n";
        return 2;
    }
    std::string input_dir = argv[1];
    std::string output_dir = argv[2];
    try {
        std::ifstream events_file = open_input(input_dir, "events.csv");
        std::ifstream permits_file = open_input(input_dir, "permits.csv");
        std::ifstream rules_file = open_input(input_dir, "rules.cfg");

        std::vector<Event> events = parse_events(events_file);
        std::vector<Permit> permits = parse_permits(permits_file);
        Rules rules = parse_rules(rules_file);

        Outcome outcome = process(events, permits, rules);
        std::ofstream(output_dir + "/results.csv") << format_results(outcome.decisions);
        std::ofstream(output_dir + "/summary.csv") << format_summary(summarize(outcome.visits));
    } catch (const std::exception& error) {
        std::cerr << "error: " << error.what() << "\n";
        return 1;
    }
    return 0;
}
