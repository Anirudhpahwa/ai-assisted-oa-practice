#!/bin/sh
mkdir -p build out
g++ -std=c++17 -Wall -Isrc src/*.cpp -o build/garage || exit 1
./build/garage data/sample out
