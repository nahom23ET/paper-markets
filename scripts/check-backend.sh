#!/usr/bin/env bash
# Formats and compiles once, then runs unit and integration tests side by side. CI runs a full `verify`.
cd "$(dirname "$0")/../backend"
log=../backend-check
summary() { grep -aE '^\[ERROR\]|Tests run:|BUILD|Total time' "$1" | grep -vE 'Help 1|re-run|Re-run|For more|dump files|^\[ERROR\] *$' | cut -c1-300 | head -45; }
# Maven compares file times, which misses changes when the computer's clock jumps. Always compile.
rm -rf target/classes target/test-classes
./mvnw -B spotless:apply test-compile > $log-compile.log 2>&1 || { summary $log-compile.log; exit 1; }
./mvnw -B surefire:test > $log-unit.log 2>&1 & unit=$!
./mvnw -B jar:jar@default-jar spring-boot:repackage@repackage failsafe:integration-test failsafe:verify > $log-it.log 2>&1 & it=$!
code=0
wait $unit || code=1
wait $it || code=1
summary $log-unit.log
summary $log-it.log
exit $code
