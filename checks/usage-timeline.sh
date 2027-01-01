#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
javac -d "$classes" app/src/main/java/br/foco/usage/UsageTimeline.java app/src/main/java/br/foco/usage/DailyLimit.java app/src/main/java/br/foco/usage/ReleaseWindow.java app/src/main/java/br/foco/usage/ForegroundApp.java checks/UsageTimelineCheck.java
java -cp "$classes" br.foco.usage.UsageTimelineCheck
