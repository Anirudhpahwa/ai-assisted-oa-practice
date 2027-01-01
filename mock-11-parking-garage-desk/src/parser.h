#pragma once

#include <istream>
#include <vector>

#include "model.h"

std::vector<Event> parse_events(std::istream& in);
std::vector<Permit> parse_permits(std::istream& in);
Rules parse_rules(std::istream& in);
