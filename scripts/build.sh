#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
#
# Builds the OpenSearch Metadata Reader fat JAR.
# Usage: ./scripts/build.sh

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

cd "$PROJECT_DIR"

echo "Building OpenSearch Metadata Reader..."
gradle build fatJar

JAR=$(ls build/libs/*-all.jar 2>/dev/null | head -1)

if [ -n "$JAR" ]; then
  echo ""
  echo "Build successful: $JAR"
else
  echo ""
  echo "Build completed but fat JAR not found. Check build output above."
  exit 1
fi
