#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
#
# Starts the OpenSearch Metadata Reader REST server.
#
# Usage:
#   ./scripts/start-server.sh                          # defaults (port 8080)
#   ./scripts/start-server.sh --port 9090              # custom port
#   ./scripts/start-server.sh --region us-west-2       # with AWS region
#   ./scripts/start-server.sh --endpoint http://...    # custom S3 endpoint

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

PORT=""
REGION=""
ENDPOINT=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --port)    PORT="$2";     shift 2 ;;
    --region)  REGION="$2";   shift 2 ;;
    --endpoint) ENDPOINT="$2"; shift 2 ;;
    -h|--help)
      echo "Usage: $0 [--port PORT] [--region AWS_REGION] [--endpoint S3_ENDPOINT]"
      echo ""
      echo "Options:"
      echo "  --port PORT          Server port (default: 8080)"
      echo "  --region REGION      Default AWS region for S3 operations"
      echo "  --endpoint URL       Custom S3 endpoint (e.g., for LocalStack/MinIO)"
      echo ""
      echo "Environment variables SERVER_PORT, AWS_REGION, S3_ENDPOINT are also supported."
      exit 0
      ;;
    *) echo "Unknown option: $1"; exit 1 ;;
  esac
done

JAR=$(ls "$PROJECT_DIR"/build/libs/*-all.jar 2>/dev/null | head -1)

if [ -z "$JAR" ]; then
  echo "Fat JAR not found. Run ./scripts/build.sh first."
  exit 1
fi

JVM_OPTS=""
[ -n "$PORT" ]     && JVM_OPTS="$JVM_OPTS -Dserver.port=$PORT"
[ -n "$REGION" ]   && JVM_OPTS="$JVM_OPTS -Daws.region=$REGION"
[ -n "$ENDPOINT" ] && JVM_OPTS="$JVM_OPTS -Ds3.endpoint=$ENDPOINT"

echo "Starting OpenSearch Metadata Reader..."
[ -n "$PORT" ]     && echo "  Port:     $PORT"
[ -n "$REGION" ]   && echo "  Region:   $REGION"
[ -n "$ENDPOINT" ] && echo "  Endpoint: $ENDPOINT"
echo ""

exec java $JVM_OPTS -jar "$JAR"
