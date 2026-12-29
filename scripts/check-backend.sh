#!/usr/bin/env bash
# Formats the code, runs every backend check and prints a short summary. The full log is backend-check.log.
cd "$(dirname "$0")/../backend"
./mvnw -B -q spotless:apply 2>&1 | grep '^\[ERROR' | head -5
./mvnw -B verify "$@" > ../backend-check.log 2>&1
code=$?
grep -E '^\[ERROR\]|Tests run:|BUILD|Total time' ../backend-check.log | grep -vE 'Help 1|re-run|Re-run|For more|dump files|^\[ERROR\] *$' | cut -c1-300 | head -45
exit $code
