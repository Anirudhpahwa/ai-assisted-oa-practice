#pragma once

#include <string>

int days_from_civil(int year, int month, int day);
bool parse_date(const std::string& text, int& days);
bool parse_timestamp(const std::string& text, int& minutes);
std::string format_day(int days);
int day_of(int minutes);
