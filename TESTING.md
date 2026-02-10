# OpenSearch Metadata Reader - Testing Documentation

## Overview

This document describes the end-to-end testing setup for the OpenSearch Metadata Reader application. The application reads OpenSearch index metadata files directly from remote cluster state storage (S3) without requiring a running OpenSearch cluster, and serves the results via a REST API.

## Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                    OpenSearch Cluster                            │
│  (writes index metadata to remote state)                        │
└─────────────────────────────────────────────────────────────────┘
                              │
                              ▼
                ┌─────────────────────────┐
                │      Amazon S3          │
                │   s3://bucket/...       │
                └─────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────────┐
│              OpenSearch Metadata Reader (REST Server)            │
│  - Reads metadata files from S3                                 │
│  - Validates Lucene checksums                                   │
│  - Parses SMILE XContent format                                 │
│  - Serves JSON via REST API                                     │
└─────────────────────────────────────────────────────────────────┘
```

## Prerequisites

1. **Java 21+** (required for OpenSearch 3.x)

2. **OpenSearch Distribution** (built from source)
   ```bash
   cd /path/to/OpenSearch
   ./gradlew clean :distribution:archives:darwin-tar:assemble
   ```

3. **Publish `opensearch-metadata` and dependencies to Maven Local**
   ```bash
   cd /path/to/OpenSearch
   ./gradlew :libs:metadata:publishToMavenLocal \
             :libs:common:publishToMavenLocal \
             :libs:core:publishToMavenLocal \
             :libs:x-content:publishToMavenLocal \
             :libs:compress:publishToMavenLocal
   ```

4. **AWS Credentials** (for S3 testing only)
   ```bash
   export AWS_ACCESS_KEY_ID=your-access-key
   export AWS_SECRET_ACCESS_KEY=your-secret-key
   export AWS_SESSION_TOKEN=your-session-token  # if using temporary credentials
   ```

---

## S3 Testing Setup

### 1. Create an S3 Bucket

```bash
aws s3 mb s3://your-bucket-name --region us-east-1
```

### 2. Set Up a Single-Node Cluster with S3

Extract the OpenSearch distribution and install the S3 repository plugin:

```bash
mkdir -p ~/opensearch-test-s3/node-1
tar xzf /path/to/opensearch-min-3.5.0-SNAPSHOT-*.tar.gz -C ~/opensearch-test-s3/node-1 --strip-components=1

# Install the repository-s3 plugin
~/opensearch-test-s3/node-1/bin/opensearch-plugin install repository-s3 --batch

# Add AWS credentials to the OpenSearch keystore
echo "$AWS_ACCESS_KEY_ID" | ~/opensearch-test-s3/node-1/bin/opensearch-keystore add -f -x s3.client.default.access_key
echo "$AWS_SECRET_ACCESS_KEY" | ~/opensearch-test-s3/node-1/bin/opensearch-keystore add -f -x s3.client.default.secret_key
echo "$AWS_SESSION_TOKEN" | ~/opensearch-test-s3/node-1/bin/opensearch-keystore add -f -x s3.client.default.session_token
```

### 3. S3 Configuration

Create or edit `~/opensearch-test-s3/node-1/config/opensearch.yml`:

```yaml
cluster.name: metadata-reader-test-s3
node.name: node-1
discovery.type: single-node

# S3 Remote cluster state configuration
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

### 4. Start the S3 Cluster

```bash
cd ~/opensearch-test-s3/node-1 && ./bin/opensearch
```

### 5. S3 Data Location

```
s3://your-bucket-name/
├── cluster-state/
│   └── <hash>/cluster-state/<base64-cluster-name>/cluster-state/<cluster-uuid>/
│       └── index/<index-uuid>/<index-uuid>/
│           └── metadata__<version>__<timestamp>__<codec-version>
└── routing-table/
```

### 6. Testing with the REST Server (S3)

```bash
# List metadata files in S3
aws s3 ls s3://your-bucket-name/cluster-state/ --recursive | grep metadata__

# Start the REST server with AWS region configured
java -Dserver.port=8080 -Daws.region=us-east-1 \
  -jar build/libs/opensearch-metadata-reader-*-all.jar

# Query metadata directly from S3 via REST API
curl "http://localhost:8080/api/metadata?path=s3://your-bucket-name/path/to/metadata__..."
```

---

## Creating Test Data

### Index 1: test-index (Basic)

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

### Index 2: logs-000001 (With Rollover Info)

```bash
# Create index template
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
        "geo_location": { "type": "geo_point" },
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

# Add documents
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

# Trigger rollover (creates rollover_info)
curl -X POST "localhost:9200/logs-write/_rollover" -H 'Content-Type: application/json' -d'{
  "conditions": { "max_docs": 3 }
}'
```

### Index 3: comprehensive-test (All Field Types)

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

### Index 4: s3-test-index (S3 Storage)

```bash
curl -X PUT "localhost:9200/s3-test-index" -H 'Content-Type: application/json' -d'{
  "settings": {
    "number_of_shards": 1,
    "number_of_replicas": 0
  },
  "mappings": {
    "properties": {
      "title": { "type": "text" },
      "content": { "type": "text" },
      "timestamp": { "type": "date" },
      "tags": { "type": "keyword" }
    }
  },
  "aliases": {
    "s3-alias": {}
  }
}'
```

---

## Data Storage Location

### S3
```
s3://your-bucket-name/cluster-state/
```

### Finding Latest Metadata File

```bash
aws s3 ls s3://your-bucket-name/cluster-state/ --recursive | grep metadata__ | sort | head -1
```

---

## Using the REST API

### Starting the Server

```bash
# Default port (8080)
java -jar build/libs/opensearch-metadata-reader-*-all.jar

# Custom port
java -Dserver.port=9090 -jar build/libs/opensearch-metadata-reader-*-all.jar

# With AWS region for S3 access
java -Dserver.port=8080 -Daws.region=us-east-1 \
  -jar build/libs/opensearch-metadata-reader-*-all.jar

# With custom S3 endpoint (e.g., for LocalStack or MinIO)
java -Dserver.port=8080 -Daws.region=us-east-1 -Ds3.endpoint=http://localhost:4566 \
  -jar build/libs/opensearch-metadata-reader-*-all.jar
```

### Configuration

| Config Key    | System Property | Environment Variable | Default |
|---------------|-----------------|---------------------|---------|
| Server port   | `server.port`   | `SERVER_PORT`       | `8080`  |
| AWS region    | `aws.region`    | `AWS_REGION`        | `null`  |
| S3 endpoint   | `s3.endpoint`   | `S3_ENDPOINT`       | `null`  |

### REST API Endpoints

**Health check:**
```bash
curl http://localhost:8080/health
```

**Full metadata (S3):**
```bash
curl "http://localhost:8080/api/metadata?path=s3://your-bucket-name/path/to/metadata-file"
```

**Aliases only:**
```bash
curl "http://localhost:8080/api/metadata/aliases?path=s3://your-bucket-name/path/to/metadata-file"
```

**Mappings only:**
```bash
curl "http://localhost:8080/api/metadata/mappings?path=s3://your-bucket-name/path/to/metadata-file"
```

**Settings only:**
```bash
curl "http://localhost:8080/api/metadata/settings?path=s3://your-bucket-name/path/to/metadata-file"
```

**Info (summary):**
```bash
curl "http://localhost:8080/api/metadata/info?path=s3://your-bucket-name/path/to/metadata-file"
```

---

## Verification Results

### What Works ✅

1. **Basic Index Metadata**
   - Index name, version, state (open/close)
   - Mapping version, settings version, aliases version
   - Routing number of shards
   - System index flag

2. **Settings**
   - All index settings parsed correctly
   - creation_date, number_of_shards, number_of_replicas, uuid, etc.

3. **Mappings**
   - All field types: text, keyword, date, integer, float, boolean, geo_point, ip, nested, object
   - Multi-fields (e.g., text with keyword sub-field)
   - Mapping source displayed as JSON

4. **Aliases**
   - Multiple aliases per index
   - Write index flag
   - Filtered aliases with routing
   - Index/search routing

5. **Shard Information**
   - Primary terms per shard
   - In-sync allocation IDs

6. **File Format**
   - Lucene CodecUtil header/footer validation
   - SMILE XContent parsing
   - Checksum verification

7. **Storage Backends**
   - Amazon S3 ✅ (direct read, no download required)
   - Extensible via `MetadataSource` interface for future backends (Azure Blob, GCS, etc.)

### Known Limitations ⚠️

1. **rolloverInfos**
   - Present in cluster state but skipped in standalone mode
   - Requires `NamedXContentRegistry` for `Condition` types
   - Graceful handling: `parser.skipChildren()`

2. **customData**
   - Requires `DiffableStringMap` parser from server module
   - Skipped gracefully when not configured

3. **Per-request MetadataSource/S3Client creation**
   - A new `MetadataSource` and S3 client is created for each REST request
   - Acceptable for a diagnostic/debugging tool but not optimized for high-throughput use

### Standalone vs Cluster Comparison

**Cluster State API (has rollover_info):**
```json
"rollover_info": {
  "logs-write": {
    "met_conditions": {
      "max_docs": 3
    },
    "time": 1770205077189
  }
}
```

**Standalone Output:**
```
NOTE: rolloverInfos and customData fields are not available in
      standalone mode. These fields require server module parsers
      (NamedXContentRegistry for RolloverInfo, DiffableStringMap
      parser for customData). Use the full OpenSearch server to
      access these fields.
```

---

## File Format Details

Index metadata files use **Lucene CodecUtil format**:

```
[Header: 4 bytes magic + codec name + version]
[Content: SMILE XContent (binary JSON)]
[Footer: checksum]
```

- Magic bytes: `3f d7 6c 17`
- Codec name: `index-metadata`
- Codec version: 1-2
- Content: NOT compressed (despite `SimpleDeflateCompressor` being available)

---

## Building the Application

### Build the Fat JAR

```bash
cd /path/to/opensearch-metadata-reader
./gradlew build
./gradlew fatJar
```

The fat JAR is produced at:
```
build/libs/opensearch-metadata-reader-*-all.jar
```

### Run the Fat JAR

```bash
# Start the server
java -Daws.region=us-east-1 -jar build/libs/opensearch-metadata-reader-*-all.jar

# Query via REST
curl "http://localhost:8080/api/metadata?path=s3://your-bucket-name/path/to/metadata-file"
```

---

## Maven Local & Dependency Setup

### What is Maven Local?

Maven Local (`~/.m2/repository/`) is a local cache/repository on your machine where Maven/Gradle stores downloaded and published artifacts. The `opensearch-metadata` library and its transitive dependencies must be published here before building this project.

### Publishing Dependencies to Maven Local

```bash
cd /path/to/OpenSearch

# Publish all required libraries
./gradlew :libs:metadata:publishToMavenLocal \
          :libs:common:publishToMavenLocal \
          :libs:core:publishToMavenLocal \
          :libs:x-content:publishToMavenLocal \
          :libs:compress:publishToMavenLocal
```

### Verify Publication

```bash
ls -la ~/.m2/repository/org/opensearch/opensearch-metadata/3.5.0-SNAPSHOT/
# Expected:
#   opensearch-metadata-3.5.0-SNAPSHOT.jar
#   opensearch-metadata-3.5.0-SNAPSHOT.pom
```

### How Dependency Resolution Works

The `build.gradle` is configured with:

```groovy
repositories {
    mavenLocal()      // Check ~/.m2/repository/ FIRST
    mavenCentral()    // Then check Maven Central
}

dependencies {
    implementation "org.opensearch:opensearch-metadata:3.5.0-SNAPSHOT"
    // Transitive deps (common, core, x-content, compress) are auto-resolved
}
```

Resolution order:
1. Check `~/.m2/repository/org/opensearch/opensearch-metadata/`
2. If not found, check Maven Central
3. If not found anywhere, build fails

### Transitive Dependency Tree

```
opensearch-metadata:3.5.0-SNAPSHOT
├── opensearch-common:3.5.0-SNAPSHOT
├── opensearch-core:3.5.0-SNAPSHOT
│   └── opensearch-common (deduplicated)
├── opensearch-x-content:3.5.0-SNAPSHOT
│   ├── jackson-core
│   ├── jackson-dataformat-smile
│   ├── jackson-dataformat-yaml
│   └── jackson-dataformat-cbor
└── opensearch-compress:3.5.0-SNAPSHOT
```

### Debugging Dependency Issues

```bash
# View full dependency tree
./gradlew dependencies --configuration runtimeClasspath

# Find why a specific dependency is included
./gradlew dependencyInsight --dependency jackson-core --configuration runtimeClasspath

# Force refresh all dependencies (ignore cache)
./gradlew build --refresh-dependencies
```

### Common Issues

| Issue | Cause | Fix |
|-------|-------|-----|
| `Could not find artifact` | Not published to Maven Local | Run `./gradlew :libs:metadata:publishToMavenLocal` |
| Stale SNAPSHOT | Gradle cached old version | `./gradlew build --refresh-dependencies` |
| `ClassNotFoundException` | Missing transitive dependency | Republish all required libs to Maven Local |

### Clean Slate: Resetting All Caches

```bash
# Clear Gradle cache
rm -rf ~/.gradle/caches/

# Clear Maven Local OpenSearch artifacts
rm -rf ~/.m2/repository/org/opensearch/

# Republish required libraries
cd /path/to/OpenSearch
./gradlew :libs:metadata:publishToMavenLocal \
          :libs:common:publishToMavenLocal \
          :libs:core:publishToMavenLocal \
          :libs:x-content:publishToMavenLocal \
          :libs:compress:publishToMavenLocal

# Build with fresh dependencies
cd /path/to/opensearch-metadata-reader
./gradlew build --refresh-dependencies
```

---

## Troubleshooting

### Cluster Won't Start
```bash
# Check if port is in use
lsof -i :9200

# Check logs
tail -f ~/opensearch-test/node-1/logs/metadata-reader-test.log
```

### S3 Credentials Error
```
SdkClientException: Failed to load credentials from IMDS
```
**Solution:** Ensure AWS credentials are added to the OpenSearch keystore:
```bash
echo "$AWS_ACCESS_KEY_ID" | ./bin/opensearch-keystore add -f -x s3.client.default.access_key
echo "$AWS_SECRET_ACCESS_KEY" | ./bin/opensearch-keystore add -f -x s3.client.default.secret_key
echo "$AWS_SESSION_TOKEN" | ./bin/opensearch-keystore add -f -x s3.client.default.session_token
```

### No Metadata Files Found
```bash
# Verify remote state is enabled
curl -s "localhost:9200/_cluster/settings?include_defaults=true&pretty" | grep remote_store

# Check S3 files
aws s3 ls s3://your-bucket-name/cluster-state/ --recursive | grep metadata__
```

### Build Fails
```bash
# Ensure opensearch-metadata is published to Maven Local
ls ~/.m2/repository/org/opensearch/opensearch-metadata/3.5.0-SNAPSHOT/

# If missing, publish from the OpenSearch repo
cd /path/to/OpenSearch
./gradlew :libs:metadata:publishToMavenLocal

# Then rebuild
cd /path/to/opensearch-metadata-reader
./gradlew build
```

### S3 Access Denied from REST Server
Ensure AWS credentials are available in the environment where the server is running:
```bash
export AWS_ACCESS_KEY_ID=your-access-key
export AWS_SECRET_ACCESS_KEY=your-secret-key
export AWS_SESSION_TOKEN=your-session-token
```

---

## Future Work

### 1. RolloverInfo Support
To fully support rollover_info, need to:
- Implement `RolloverInfoXContentParser` interface
- Register `Condition` types (MaxDocsCondition, MaxAgeCondition, etc.)
- Requires `NamedXContentRegistry` setup

### 2. CustomData Support
To support customData:
- Implement `CustomDataXContentParser` interface
- Handle `DiffableStringMap` format

### 3. Serialization (Write Support)
- `RemoteIndexMetadataModel.serialize()` currently throws `UnsupportedOperationException`
- Planned for future implementation

### 4. Additional Storage Backends
- Azure Blob Storage — implement `MetadataSource` with `az://` or `wasbs://` scheme
- Google Cloud Storage — implement `MetadataSource` with `gs://` scheme
- MinIO (works today via S3-compatible endpoint with custom `S3_ENDPOINT`)

---

## Quick Reference Commands

### Publish Dependencies to Maven Local
```bash
cd /path/to/OpenSearch
./gradlew :libs:metadata:publishToMavenLocal \
          :libs:common:publishToMavenLocal \
          :libs:core:publishToMavenLocal \
          :libs:x-content:publishToMavenLocal \
          :libs:compress:publishToMavenLocal
```

### Build and Run
```bash
cd /path/to/opensearch-metadata-reader
./gradlew fatJar
java -jar build/libs/opensearch-metadata-reader-*-all.jar
```

### Query REST API
```bash
# Health check
curl http://localhost:8080/health

# Read from S3
curl "http://localhost:8080/api/metadata?path=s3://your-bucket-name/path/to/metadata-file&region=us-east-1"
```

## References

- [Remote Cluster State Design](https://github.com/opensearch-project/OpenSearch/issues/7773)
- [Lucene CodecUtil](https://lucene.apache.org/core/9_0_0/core/org/apache/lucene/codecs/CodecUtil.html)
- [SMILE Format](https://github.com/FasterXML/smile-format-specification)
