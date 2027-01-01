#include "fee.h"

#include <algorithm>

namespace {
const int kBlockMinutes = 24 * 60;
}

// Price of one block at the hourly rate.
int block_fee(int minutes, int rate_cents_per_hour) {
    int hours = minutes / 60 + 1;
    return hours * rate_cents_per_hour;
}

// Price of a whole stay.
int stay_fee(int minutes, int rate_cents_per_hour, int daily_cap_cents) {
    int total = 0;
    for (int left = minutes; left > 0; left -= kBlockMinutes) {
        int block = std::min(left, kBlockMinutes);
        total += block_fee(block, rate_cents_per_hour);
    }
    return std::min(total, daily_cap_cents);
}
