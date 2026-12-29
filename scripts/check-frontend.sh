#!/usr/bin/env bash
# Lint, tests and build at the same time.
cd "$(dirname "$0")/../frontend"
npm run -s lint & lint=$!
(set -o pipefail; npm test 2>&1 | tail -45) & test=$!
(set -o pipefail; npm run -s build 2>&1 | tail -3) & build=$!
code=0
wait $lint || { echo "LINT FAILED"; code=1; }
wait $test || code=1
wait $build || code=1
exit $code
