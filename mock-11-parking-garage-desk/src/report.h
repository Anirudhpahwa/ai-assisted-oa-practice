#pragma once

#include <string>
#include <vector>

#include "model.h"

std::vector<DaySummary> summarize(const std::vector<Visit>& visits);
std::string format_results(const std::vector<Decision>& decisions);
std::string format_summary(const std::vector<DaySummary>& summaries);
