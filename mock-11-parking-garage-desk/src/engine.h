#pragma once

#include <vector>

#include "model.h"

Outcome process(const std::vector<Event>& events, const std::vector<Permit>& permits, const Rules& rules);
