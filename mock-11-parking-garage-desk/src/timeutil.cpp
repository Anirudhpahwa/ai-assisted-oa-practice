#include "timeutil.h"

#include <cctype>
#include <cstdio>

namespace {

const int kMinutesPerDay = 24 * 60;

bool is_leap(int year) {
    return year % 4 == 0;
}

int days_in_month(int year, int month) {
    static const int kDays[] = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
    if (month == 2 && is_leap(year)) {
        return 29;
    }
    return kDays[month - 1];
}

bool digits_at(const std::string& text, std::size_t from, std::size_t count, int& out) {
    int value = 0;
    for (std::size_t i = from; i < from + count; ++i) {
        if (!std::isdigit(static_cast<unsigned char>(text[i]))) {
            return false;
        }
        value = value * 10 + (text[i] - '0');
    }
    out = value;
    return true;
}

}  // namespace

// Days since 1970-01-01 for a calendar date (proleptic Gregorian).
int days_from_civil(int year, int month, int day) {
    year -= month <= 2 ? 1 : 0;
    int era = (year >= 0 ? year : year - 399) / 400;
    int year_of_era = year - era * 400;
    int day_of_year = (153 * (month + (month > 2 ? -3 : 9)) + 2) / 5 + day - 1;
    int day_of_era = year_of_era * 365 + year_of_era / 4 - year_of_era / 100 + day_of_year;
    return era * 146097 + day_of_era - 719468;
}

bool parse_date(const std::string& text, int& days) {
    int year = 0;
    int month = 0;
    int day = 0;
    if (text.size() != 10 || text[4] != '-' || text[7] != '-') {
        return false;
    }
    if (!digits_at(text, 0, 4, year) || !digits_at(text, 5, 2, month) || !digits_at(text, 8, 2, day)) {
        return false;
    }
    if (year < 1970 || month < 1 || month > 12 || day < 1 || day > days_in_month(year, month)) {
        return false;
    }
    days = days_from_civil(year, month, day);
    return true;
}

bool parse_timestamp(const std::string& text, int& minutes) {
    int days = 0;
    int hours = 0;
    int mins = 0;
    if (text.size() != 16 || text[10] != ' ' || text[13] != ':') {
        return false;
    }
    if (!parse_date(text.substr(0, 10), days)) {
        return false;
    }
    if (!digits_at(text, 11, 2, hours) || !digits_at(text, 14, 2, mins)) {
        return false;
    }
    if (hours > 23 || mins > 59) {
        return false;
    }
    minutes = days * kMinutesPerDay + hours * 60 + mins;
    return true;
}

std::string format_day(int days) {
    int z = days + 719468;
    int era = (z >= 0 ? z : z - 146096) / 146097;
    int day_of_era = z - era * 146097;
    int year_of_era = (day_of_era - day_of_era / 1460 + day_of_era / 36524 - day_of_era / 146096) / 365;
    int day_of_year = day_of_era - (365 * year_of_era + year_of_era / 4 - year_of_era / 100);
    int mp = (5 * day_of_year + 2) / 153;
    int day = day_of_year - (153 * mp + 2) / 5 + 1;
    int month = mp < 10 ? mp + 3 : mp - 9;
    int year = year_of_era + era * 400 + (month <= 2 ? 1 : 0);
    char buffer[16];
    std::snprintf(buffer, sizeof buffer, "%04d-%02d-%02d", year, month, day);
    return buffer;
}

int day_of(int minutes) {
    return minutes / kMinutesPerDay;
}
