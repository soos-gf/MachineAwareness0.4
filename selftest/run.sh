#!/bin/sh
# Запуск самотеста логики (нужен только JDK 17+, Minecraft не требуется).
set -e
cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
javac -d "$OUT" src/main/java/dev/machineawareness/core/SignalMap.java src/main/java/dev/machineawareness/world/StreetGraph.java selftest/SelfTest.java
java -cp "$OUT" SelfTest
