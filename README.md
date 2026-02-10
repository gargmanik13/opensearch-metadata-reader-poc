# OpenSearch Metadata Reader

A standalone REST server for reading and serving OpenSearch index metadata from S3. Built on the `opensearch-metadata` library (`libs/metadata`), this tool operates independently of the OpenSearch server module.

## Overview

OpenSearch stores index metadata as binary blobs in SMILE format with Lucene checksums. This tool reads those metadata blobs from Amazon S3, deserializes them using the `opensearch-metadata` library, and exposes the parsed metadata through a JSON REST API.

Use cases include:

- Inspecting index metadata from remote store snapshots without a running OpenSearch cluster
- Debugging index settings, mappings, and aliases from S3-backed metadata
- Building tooling that reads OpenSearch metadata programmatically via HTTP

## Project Structure

```
opensearch-metadata-reader-poc/
├── build.gradle
├── settings.gradle
├── README.md
├── TESTING.md
├── scripts/
│   └── publish-opensearch-libs.sh        # Publish deps to Maven Local
└── src/
    ├── main/java/org/opensearch/metadata/reader/
    │   ├── MetadataReaderApp.java                # Entry point
    │   ├── compress/
    │   │   └── SimpleDeflateCompressor.java      # DEFLATE compression
    │   ├── service/
    │   │   ├── MetadataReaderException.java      # Reader exceptions
    │   │   └── MetadataReaderService.java        # Core read logic
    │   ├── source/
    │   │   ├── MetadataSource.java               # Storage interface
    │   │   └── S3MetadataSource.java             # S3 backend
    │   └── rest/
    │       ├── MetadataReaderServer.java          # HTTP server
    │       ├── exception/
    │       │   └── IndexNotFoundException.java
    │       ├── format/
    │       │   ├── OutputFormatter.java
    │       │   ├── Table.java
    │       │   ├── TableRenderer.java
    │       │   └── Tabulatable.java
    │       ├── handler/
    │       │   ├── RestHandler.java               # Handler interface
    │       │   ├── HealthHandler.java
    │       │   └── IndexMetadataHandler.java
    │       └── response/
    │           ├── ErrorResponse.java
    │           ├── GetIndexMetadataResponse.java
    │           ├── HealthResponse.java
    │           ├── IndexAliasesResponse.java
    │           ├── IndexMappingsResponse.java
    │           └── IndexSettingsResponse.java
    └── test/java/org/opensearch/metadata/reader/
        └── rest/
            ├── RestTestBase.java                  # Random model generators
            └── RestTestBaseTests.java             # Test helper validation
```

## Building

### Prerequisites

- Java 21 or later
- Gradle (or use the included `gradlew` wrapper)
- A local clone of the [OpenSearch](https://github.com/opensearch-project/OpenSearch) repository

### Step 1: Publish OpenSearch Libraries to Maven Local

The `opensearch-metadata` library (version `3.5.0-SNAPSHOT`) and its transitive dependencies must be published to your local Maven repository:

```bash
cd /path/to/OpenSearch
./gradlew :libs:opensearch-metadata:publishToMavenLocal
./gradlew :libs:opensearch-common:publishToMavenLocal
./gradlew :libs:opensearch-core:publishToMavenLocal
./gradlew :libs:opensearch-x-content:publishToMavenLocal
./gradlew :libs:opensearch-compress:publishToMavenLocal
```

Or use the helper script:

```bash
./scripts/publish-opensearch-libs.sh /path/to/OpenSearch
```

### Step 2: Build the Application

```bash
./gradlew build fatJar
```

This produces a standalone fat JAR at `build/libs/opensearch-metadata-reader-1.0.0-SNAPSHOT-all.jar`.

## Running the Server

The `application` plugin provides a built-in run task that forwards system properties:

```bash
# Default (port 8080)
./gradlew run

# Custom configuration
./gradlew run -Dserver.port=9090 -Daws.region=us-west-2 -Ds3.bucket=my-bucket
```

Or run the fat JAR directly:

```bash
java -jar build/libs/opensearch-metadata-reader-1.0.0-SNAPSHOT-all.jar

java -Dserver.port=9090 \
     -Daws.region=us-west-2 \
     -Ds3.endpoint=https://s3.us-west-2.amazonaws.com \
     -Ds3.bucket=my-bucket \
     -jar build/libs/opensearch-metadata-reader-1.0.0-SNAPSHOT-all.jar
```

## Configuration

Resolved in order: system property → environment variable → default.

| Config | System Property | Environment Variable | Default |
|--------|----------------|---------------------|---------|
| Server port | `server.port` | `SERVER_PORT` | `8080` |
| AWS region | `aws.region` | `AWS_REGION` | _(none)_ |
| S3 endpoint | `s3.endpoint` | `S3_ENDPOINT` | _(none)_ |
| S3 bucket | `s3.bucket` | `S3_BUCKET` | _(none)_ |

## REST API

### Endpoints

| Endpoint | Description |
|----------|-------------|
| `GET /{index}` | Full index metadata as JSON |
| `GET /{index}/_aliases` | Aliases only |
| `GET /{index}/_mappings` | Mappings only |
| `GET /{index}/_settings` | Settings only |
| `GET /_health` | Service health check |

### Query Parameters

| Parameter | Required | Description |
|-----------|----------|-------------|
| `path` | Yes | S3 URI (`s3://bucket/key`) pointing to the metadata file |
| `region` | No | AWS region override for this request |
| `endpoint` | No | Custom S3 endpoint URL override |
| `pretty` | No | Pretty-print JSON output |
| `format` | No | Output format: `json` (default), `yaml`, `table` |
| `v` | No | Include headers in table output |
| `h` | No | Select specific columns for table output |
| `s` | No | Sort specification for table output |

### Examples

```bash
# Full metadata from S3
curl "http://localhost:8080/my-index?path=s3://bucket/path/to/metadata-file"

# Pretty-printed
curl "http://localhost:8080/my-index?path=s3://bucket/path/to/metadata-file&pretty"

# Aliases only
curl "http://localhost:8080/my-index/_aliases?path=s3://bucket/path/to/metadata-file"

# Mappings only
curl "http://localhost:8080/my-index/_mappings?path=s3://bucket/path/to/metadata-file"

# Settings only
curl "http://localhost:8080/my-index/_settings?path=s3://bucket/path/to/metadata-file"

# Per-request region override
curl "http://localhost:8080/my-index?path=s3://bucket/path/to/metadata-file&region=eu-west-1"

# Health check
curl "http://localhost:8080/_health"
```

## Architecture

```
                    ┌─────────────────────────────────────────────┐
                    │              MetadataReaderApp               │
                    │         (config + wiring + entry point)      │
                    └──────────────────┬──────────────────────────┘
                                       │
                    ┌──────────────────▼──────────────────────────┐
                    │          MetadataReaderServer (rest/)        │
                    │   Javalin HTTP server + exception handling   │
                    │   OutputFormatter (json / yaml / table)      │
                    └──────┬──────────────────────────┬───────────┘
                           │                          │
              ┌────────────▼────────┐    ┌────────────▼────────────┐
              │    HealthHandler    │    │  IndexMetadataHandler   │
              │   GET /_health      │    │  GET /{index}[/_*]     │
              └─────────────────────┘    └────────────┬────────────┘
                                                      │
                                      ┌───────────────▼───────────┐
                                      │  MetadataReaderService    │
                                      │       (service/)          │
                                      │  Source factory + deser   │
                                      └───────────────┬───────────┘
                                                      │
                                      ┌───────────────▼───────────┐
                                      │  MetadataSource (source/) │
                                      │  └─ S3MetadataSource      │
                                      │     (AWS SDK v2 S3 read)  │
                                      └───────────────────────────┘
```

Request flow: HTTP request → `MetadataReaderServer` routes to handler → `IndexMetadataHandler` calls `MetadataReaderService` → service resolves a `MetadataSource` by URI scheme → source streams raw bytes → `RemoteIndexMetadataModel` (from `libs/metadata`) deserializes SMILE + Lucene checksums → response object → `OutputFormatter` serializes to requested format.

## AWS Credentials

The S3 client uses the AWS SDK v2 default credential chain. In order of precedence:

1. Environment variables (`AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `AWS_SESSION_TOKEN`)
2. Java system properties (`aws.accessKeyId`, `aws.secretAccessKey`)
3. AWS credentials file (`~/.aws/credentials`)
4. IAM instance profile (EC2) or container credentials (ECS)

## Known Limitations

| Limitation | Detail |
|-----------|--------|
| `rolloverInfos` | Skipped — requires `NamedXContentRegistry` for `Condition` types |
| `customData` | Skipped — requires `DiffableStringMap` parser from server module |
| Per-request S3Client | New client per request; acceptable for diagnostics, not high-throughput |

## Dependencies

| Dependency | Version | Purpose |
|-----------|---------|---------|
| `opensearch-metadata` | 3.5.0-SNAPSHOT | Index metadata deserialization (SMILE + Lucene CodecUtil) |
| AWS SDK v2 (S3, Auth) | 2.21.0 | S3 object reads |
| Javalin | 6.7.0 | Lightweight HTTP server |
| Jackson Databind | 2.20.1 | JSON serialization |
| SLF4J Simple | 2.17 | Logging (Javalin requirement) |
| randomizedtesting | 2.7.1 | Test framework (aligned with OpenSearch) |

## License

This project is licensed under the Apache License 2.0. See [LICENSE](../LICENSE.txt) for details.
