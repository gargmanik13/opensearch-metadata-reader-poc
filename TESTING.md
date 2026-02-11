# OpenSearch Metadata Reader — Testing Guide

This document covers end-to-end testing of the OpenSearch Metadata Reader against a real OpenSearch cluster with S3-backed remote cluster state.

## Prerequisites

1. **Java 21+** (required for OpenSearch 3.x)

2. **OpenSearch distribution** (built from source):
   ```bash
   cd /path/to/OpenSearch
   ./gradlew clean :distribution:archives:darwin-tar:assemble
   ```

3. **OpenSearch libs published to Maven Local** (see [README](README.md#step-1-publish-opensearch-libraries-to-maven-local))

4. **AWS credentials** for S3 access:
   ```bash
   export AWS_ACCESS_KEY_ID=your-access-key
   export AWS_SECRET_ACCESS_KEY=your-secret-key
   export AWS_SESSION_TOKEN=your-session-token  # if using temporary credentials
   ```

## Setting Up an S3-Backed Test Cluster

### 1. Create an S3 Bucket

```bash
aws s3 mb s3://your-bucket-name --region us-east-1
```

### 2. Extract and Configure OpenSearch

```bash
mkdir -p ~/opensearch-test-s3/node-1
tar xzf /path/to/opensearch-min-3.5.0-SNAPSHOT-*.tar.gz \
    -C ~/opensearch-test-s3/node-1 --strip-components=1

# Install the S3 repository plugin
~/opensearch-test-s3/node-1/bin/opensearch-plugin install repository-s3 --batch

# Add AWS credentials to the keystore
echo "$AWS_ACCESS_KEY_ID"     | ~/opensearch-test-s3/node-1/bin/opensearch-keystore add -f -x s3.client.default.access_key
echo "$AWS_SECRET_ACCESS_KEY" | ~/opensearch-test-s3/node-1/bin/opensearch-keystore add -f -x s3.client.default.secret_key
echo "$AWS_SESSION_TOKEN"     | ~/opensearch-test-s3/node-1/bin/opensearch-keystore add -f -x s3.client.default.session_token
```

### 3. Configure Remote Cluster State

Edit `~/opensearch-test-s3/node-1/config/opensearch.yml`:

```yaml
cluster.name: metadata-reader-test-s3
node.name: node-1
discovery.type: single-node

# Remote cluster state → S3
node.attr.remote_publication.state.repository: s3-cluster-state
node.attr.remote_publication.routing_table.repository: s3-routing-table
node.attr.remote_publication.repository.s3-cluster-state.type: s3
node.attr.remote_publication.repository.s3-cluster-state.settings.bucket: your-bucket-name
node.attr.remote_publication.repository.s3-cluster-state.settings.region: us-east-1
node.attr.remote_publication.repository.s3-cluster-state.settings.base_path: cluster-state
node.attr.remote_publication.repository.s3-routing-table.type: s3
node.attr.remote_publication.repository.s3-routing-table.settings.bucket: your-bucket-name
node.attr.remote_publication.repository.s3-routing-table.settings.region: us-east-1
node.attr.remote_publication.repository.s3-routing-table.settings.base_path: routing-table

cluster.remote_store.state.enabled: true
cluster.remote_store.publication.enabled: true
```

### 4. Start the Cluster

```bash
cd ~/opensearch-test-s3/node-1 && ./bin/opensearch
```

## Creating Test Data

### Basic Index

```bash
curl -X PUT "localhost:9200/test-index" -H 'Content-Type: application/json' -d'{
  "mappings": {
    "properties": {
      "title": { "type": "text" },
      "content": { "type": "text" },
      "timestamp": { "type": "date" }
    }
  }
}'
```

### Index with Rollover

```bash
# Create template
curl -X PUT "localhost:9200/_index_template/logs-template" -H 'Content-Type: application/json' -d'{
  "index_patterns": ["logs-*"],
  "template": {
    "settings": { "number_of_shards": 1, "number_of_replicas": 0 },
    "mappings": {
      "properties": {
        "message": { "type": "text" },
        "level": { "type": "keyword" },
        "timestamp": { "type": "date" },
        "host": { "type": "keyword" },
        "response_time": { "type": "float" },
        "is_error": { "type": "boolean" }
      }
    }
  }
}'

# Create initial index with aliases
curl -X PUT "localhost:9200/logs-000001" -H 'Content-Type: application/json' -d'{
  "aliases": {
    "logs-write": { "is_write_index": true },
    "logs-read": {}
  }
}'

# Add documents and trigger rollover
for i in {1..5}; do
  curl -X POST "localhost:9200/logs-write/_doc" -H 'Content-Type: application/json' -d"{
    \"message\": \"Test log message $i\",
    \"level\": \"INFO\",
    \"timestamp\": \"$(date -u +%Y-%m-%dT%H:%M:%SZ)\",
    \"host\": \"server-$i\",
    \"response_time\": $((RANDOM % 100)).$((RANDOM % 99)),
    \"is_error\": false
  }"
done

curl -X POST "localhost:9200/logs-write/_rollover" -H 'Content-Type: application/json' -d'{
  "conditions": { "max_docs": 3 }
}'
```

### Comprehensive Index (All Field Types)

```bash
curl -X PUT "localhost:9200/comprehensive-test" -H 'Content-Type: application/json' -d'{
  "settings": {
    "number_of_shards": 2,
    "number_of_replicas": 0
  },
  "mappings": {
    "properties": {
      "title": { "type": "text" },
      "content": { "type": "text", "fields": { "keyword": { "type": "keyword" } } },
      "status": { "type": "keyword" },
      "created_at": { "type": "date" },
      "count": { "type": "integer" },
      "price": { "type": "float" },
      "is_active": { "type": "boolean" },
      "location": { "type": "geo_point" },
      "ip_address": { "type": "ip" },
      "nested_field": {
        "type": "nested",
        "properties": {
          "name": { "type": "keyword" },
          "value": { "type": "integer" }
        }
      },
      "object_field": {
        "type": "object",
        "properties": {
          "sub1": { "type": "keyword" },
          "sub2": { "type": "text" }
        }
      }
    }
  },
  "aliases": {
    "comprehensive-alias": {},
    "comprehensive-write": { "is_write_index": true },
    "comprehensive-filtered": {
      "filter": { "term": { "status": "active" } },
      "routing": "1"
    }
  }
}'
```

## Running the REST Server

```bash
# Build
./gradlew build fatJar

# Option 1: Run via Gradle
./gradlew run -Dremote.store=s3://your-bucket-name -Daws.region=us-east-1

# Option 2: Run the fat JAR directly
java -Dremote.store=s3://your-bucket-name -Daws.region=us-east-1 \
  -jar build/libs/opensearch-metadata-reader-1.0.0-SNAPSHOT-all.jar
```

## Testing the Endpoints

### List All Indices

```bash
# JSON (default)
curl "http://localhost:8080/_cat/indices"

# Pretty JSON
curl "http://localhost:8080/_cat/indices?pretty"

# Table format
curl "http://localhost:8080/_cat/indices?format=table&v"
```

Expected table output:
```
index               uuid
test-index          abc123def456
logs-000001         ghi789jkl012
comprehensive-test  mno345pqr678
```

### Get Index Metadata

```bash
# Full metadata
curl "http://localhost:8080/test-index"
curl "http://localhost:8080/test-index?pretty"

# Aliases only
curl "http://localhost:8080/comprehensive-test/_aliases?pretty"

# Mappings only
curl "http://localhost:8080/comprehensive-test/_mappings?pretty"

# Settings only
curl "http://localhost:8080/comprehensive-test/_settings?pretty"
```

### Per-Request Overrides

```bash
# Override remote store and region for a single request
curl "http://localhost:8080/my-index?remote_store=s3://other-bucket&region=eu-west-1"
```

### Health Check

```bash
curl "http://localhost:8080/_health?pretty"
```

Expected output:
```json
{
  "status": "healthy",
  "version": "1.0.0",
  "uptime_millis": 12345,
  "storage_backends": [
    {
      "type": "s3",
      "status": "healthy",
      "details": "Configured remote store: s3://your-bucket-name"
    }
  ]
}
```

### Error Cases

```bash
# Index not found
curl "http://localhost:8080/nonexistent-index?pretty"
# → 404 "no such index [nonexistent-index]"

# No remote store configured (if server started without -Dremote.store)
curl "http://localhost:8080/test-index"
# → 400 "Missing required parameter: remote_store"

# Invalid remote store URI
curl "http://localhost:8080/test-index?remote_store=gcs://bucket"
# → 400 "Unsupported remote store scheme: gcs://bucket. Supported schemes: s3://"

# Empty bucket / no cluster data
curl "http://localhost:8080/test-index?remote_store=s3://empty-bucket"
# → 400 "No cluster name found at: s3://empty-bucket/cluster-state/"
```

## Unit Tests

Unit tests use the [randomizedtesting](https://github.com/randomizedtesting/randomizedtesting) framework. The test base class `RestTestBase` provides random data generators for building `IndexMetadataModel` fixtures.

```bash
./gradlew test
```

## Verification Checklist

### What Works

- Manifest-based index discovery (no manual S3 paths needed)
- Listing all indices from the cluster manifest
- Index name, version, state, shard count, system flag
- All index settings (creation_date, number_of_shards, uuid, etc.)
- All mapping field types (text, keyword, date, nested, geo_point, ip, etc.)
- Multiple aliases per index, write index flag, filtered aliases with routing
- Primary terms and in-sync allocation IDs per shard
- Lucene CodecUtil header/footer validation and checksum verification
- SMILE XContent parsing
- S3 direct read (no download required)
- Per-request remote store and region overrides

### Known Limitations

| Limitation | Detail |
|-----------|--------|
| `rolloverInfos` | Skipped — requires `NamedXContentRegistry` for `Condition` types |
| `customData` | Skipped — requires `DiffableStringMap` parser from server module |
| Per-request S3Client | New client per request; acceptable for diagnostics, not high-throughput |
| S3 listing pagination | First page only (1000 objects); sufficient for typical clusters |
| Single cluster per bucket | Uses first cluster name found under `cluster-state/` base path |

## File Format Reference

Index metadata files use Lucene CodecUtil format:

```
[Header: 4 bytes magic (3f d7 6c 17) + codec name + version]
[Content: SMILE XContent (binary JSON)]
[Footer: checksum]
```

- Codec name: `index-metadata`
- Codec version: 1–2
- Content is NOT compressed despite `SimpleDeflateCompressor` being available

Manifest files use the same format:

```
[Header: 4 bytes magic + "cluster-metadata-manifest" + version]
[Content: SMILE XContent, optionally DEFLATE compressed]
[Footer: checksum]
```

- Codec name: `cluster-metadata-manifest`
- Codec version: 0–4
- Content may be DEFLATE compressed

## Troubleshooting

| Problem | Solution |
|---------|----------|
| Cluster won't start | Check `lsof -i :9200` for port conflicts; check logs in `~/opensearch-test-s3/node-1/logs/` |
| `SdkClientException: Failed to load credentials from IMDS` | Add AWS credentials to the OpenSearch keystore (see setup above) |
| No metadata files in S3 | Verify `cluster.remote_store.state.enabled: true` in opensearch.yml; check `curl localhost:9200/_cluster/settings?include_defaults=true` |
| Build fails with missing artifact | Run `./scripts/publish-opensearch-libs.sh /path/to/OpenSearch` (see [README](README.md#step-1-publish-opensearch-libraries-to-maven-local)) |
| S3 access denied from REST server | Ensure `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` are exported in the server's environment |
| "No cluster name found at: ..." | Verify the bucket name is correct and contains OpenSearch remote state data |
| "no such index [X]" | Run `/_cat/indices` first to see available indices |

## References

- [Remote Cluster State Design](https://github.com/opensearch-project/OpenSearch/issues/7773)
- [Lucene CodecUtil](https://lucene.apache.org/core/9_0_0/core/org/apache/lucene/codecs/CodecUtil.html)
- [SMILE Format](https://github.com/FasterXML/smile-format-specification)
