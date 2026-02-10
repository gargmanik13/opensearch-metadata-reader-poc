#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
#
# Publishes opensearch-metadata and its transitive dependencies to Maven Local.
# Usage: ./scripts/publish-opensearch-libs.sh /path/to/OpenSearch

set -euo pipefail

OPENSEARCH_DIR="${1:-}"

if [ -z "$OPENSEARCH_DIR" ]; then
  echo "Usage: $0 <path-to-opensearch-repo>"
  echo ""
  echo "Publishes opensearch-metadata and transitive dependencies to ~/.m2/repository/"
  echo "so this project can resolve them via mavenLocal()."
  exit 1
fi

if [ ! -f "$OPENSEARCH_DIR/gradlew" ]; then
  echo "Error: $OPENSEARCH_DIR does not appear to be an OpenSearch checkout (no gradlew found)."
  exit 1
fi

echo "Publishing OpenSearch libraries to Maven Local from: $OPENSEARCH_DIR"
echo ""

cd "$OPENSEARCH_DIR"

LIBS=(
  ":libs:opensearch-metadata"
  ":libs:opensearch-common"
  ":libs:opensearch-core"
  ":libs:opensearch-x-content"
  ":libs:opensearch-compress"
)

for lib in "${LIBS[@]}"; do
  echo "Publishing $lib ..."
  ./gradlew "${lib}:publishToMavenLocal" --quiet
done

echo ""
echo "Done. Verify with:"
echo "  ls ~/.m2/repository/org/opensearch/opensearch-metadata/3.5.0-SNAPSHOT/"
