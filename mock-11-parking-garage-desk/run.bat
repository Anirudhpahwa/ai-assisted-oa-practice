@echo off
if not exist build mkdir build
if not exist out mkdir out
g++ -std=c++17 -Wall -Isrc src\text.cpp src\timeutil.cpp src\parser.cpp src\fee.cpp src\engine.cpp src\report.cpp src\main.cpp -o build\garage.exe
if errorlevel 1 exit /b 1
build\garage.exe data\sample out
