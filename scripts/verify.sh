#!/usr/bin/env bash
# Full pre-commit verification: Kotlin style, unit tests, debug APK, repository checks.
# --fix: first apply the hunks ktlintCheck reports (reported lines only, unlike spotlessApply).
set -euo pipefail
cd "$(dirname "$0")/.."

GRADLE=(./gradlew -q "-Pkotlin.daemon.jvmargs=-Xmx6g -XX:MaxMetaspaceSize=1g")

if [[ "${1:-}" == "--fix" ]]; then
    report=$(mktemp)
    trap 'rm -f "$report"' EXIT
    # One pass may uncover further violations.
    for _ in 1 2 3 4; do
        "${GRADLE[@]}" ktlintCheck --continue >"$report" 2>&1 && break
        node scripts/apply-ktlint-report.js "$report"
    done
fi

"${GRADLE[@]}" ktlintCheck :app:testGithubDebugUnitTest :app:assembleGithubDebug
node scripts/check.js
