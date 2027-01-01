#pragma once

int block_fee(int minutes, int rate_cents_per_hour);
int stay_fee(int minutes, int rate_cents_per_hour, int daily_cap_cents);
