# OpenSearch Metadata Reader

A standalone REST server for reading and serving OpenSearch index metadata from S3. Built on the `opensearch-metadata` library (`libs/metadata`), this tool operates independently of the OpenSearch server module.

## Overview

OpenSearch stores index metadata as binary blobs in SMILE format with Lucene checksums. This tool reads those metadata blobs from Amazon S3, deserializes them using the `opensearch-metadata` library, and exposes the parsed metadata through a JSON REST API.

Use cases include:

- Inspecting index metadata from remote store snapshots without a running OpenSearch cluster
- Debugging index settings, mappings, and aliases from S3-backed metadata
- Building tooling that reads OpenSearch metadata programmatically via HTTP

## Building

### Prerequisites

- Java 21 or later
- Gradle
- A local clone of the [OpenSearch](https://github.com/opensearch-project/OpenSearch) repository

### Step 1: Publish OpenSearch Libraries to Maven Local

The `opensearch-metadata` library (version `3.5.0-SNAPSHOT`) and its transitive dependencies must be published to your local Maven repository. From your OpenSearch checkout:

```bash
cd /path/to/OpenSearch
./gradlew :libs:opensearch-metadata:publishToMavenLocal
./gradlew :libs:opensearch-common:publishToMavenLocal
./gradlew :libs:opensearch-core:publishToMavenLocal
./gradlew :libs:opensearch-x-content:publishToMavenLocal
./gradlew :libs:opensearch-compress:publishToMavenLocal
```

The build is configured with `mavenLocal()` as a repository source, so Gradle will resolve these dependencies from `~/.m2/repository/`.

### Step 2: Build the Application

```bash
gradle build
gradle fatJar
```

This produces a standalone fat JAR at `build/libs/opensearch-metadata-reader-1.0.0-SNAPSHOT-all.jar` with all dependencies included.

## Running the Server

Start the server with default settings (port 8080):

```bash
java -jar build/libs/opensearch-metadata-reader-1.0.0-SNAPSHOT-all.jar
```

Start with custom configuration:

```bash
java -Dserver.port=9090 \
     -Daws.region=us-west-2 \
     -Ds3.endpoint=https://s3.us-west-2.amazonaws.com \
     -jar build/libs/opensearch-metadata-reader-1.0.0-SNAPSHOT-all.jar
```

## Configuration

Configuration is resolved in the following order of precedence:

1. **System property** (highest priority)
2. **Environment variable** (fallback)
3. **Default value** (lowest priority)

| Config | System Property | Environment Variable | Default |
|--------|----------------|---------------------|---------|
| Server port | `server.port` | `SERVER_PORT` | `8080` |
| AWS region | `aws.region` | `AWS_REGION` | _(none)_ |
| S3 endpoint | `s3.endpoint` | `S3_ENDPOINT` | _(none)_ |

### Examples

```bash
# Via system properties
java -Dserver.port=9090 -Daws.region=us-west-2 \
     -jar build/libs/opensearch-metadata-reader-1.0.0-SNAPSHOT-all.jar

# Via environment variables
export SERVER_PORT=9090
export AWS_REGION=us-west-2
java -jar build/libs/opensearch-metadata-reader-1.0.0-SNAPSHOT-all.jar

# Mixed: system properties take precedence over environment variables
AWS_REGION=us-east-1 java -Daws.region=us-west-2 \
     -jar build/libs/opensearch-metadata-reader-1.0.0-SNAPSHOT-all.jar
# Result: region = us-west-2 (system property wins)
```

## REST API Endpoints

### Endpoints

| Endpoint | Description |
|----------|-------------|
| `GET /api/metadata?path=<path>` | Full index metadata as JSON |
| `GET /api/metadata/aliases?path=<path>` | Aliases only |
| `GET /api/metadata/mappings?path=<path>` | Mappings only |
| `GET /api/metadata/settings?path=<path>` | Settings only |
| `GET /api/metadata/info?path=<path>` | Basic index info (state, version, shard count) |
| `GET /health` | Health check |

### Query Parameters

| Parameter | Required | Description |
|-----------|----------|-------------|
| `path` | Yes | S3 URI (`s3://bucket/key`) |
| `region` | No | AWS region override for this request (overrides server default) |
| `endpoint` | No | Custom S3 endpoint URL override for this request |
| `pretty` | No | Pretty-print JSON output (`?pretty` or `?pretty=true`) |

### Examples with curl

**Read full metadata from S3:**

```bash
curl "http://localhost:8080/api/metadata?path=s3://your-bucket-name/path/to/index-metadata"
```

**Pretty-printed output:**

```bash
curl "http://localhost:8080/api/metadata?path=s3://your-bucket-name/path/to/index-metadata&pretty"
```

**Aliases only:**

```bash
curl "http://localhost:8080/api/metadata/aliases?path=s3://your-bucket-name/path/to/index-metadata"
```

**Mappings only:**

```bash
curl "http://localhost:8080/api/metadata/mappings?path=s3://your-bucket-name/path/to/index-metadata"
```

**Settings only:**

```bash
curl "http://localhost:8080/api/metadata/settings?path=s3://your-bucket-name/path/to/index-metadata"
```

**Basic index info:**

```bash
curl "http://localhost:8080/api/metadata/info?path=s3://your-bucket-name/path/to/index-metadata"
```

**Health check:**

```bash
curl "http://localhost:8080/health"
```

**Per-request region and endpoint overrides:**

```bash
curl "http://localhost:8080/api/metadata?path=s3://your-bucket-name/path/to/index-metadata&region=eu-west-1&endpoint=https://s3.eu-west-1.amazonaws.com"
```

## Scripts

Helper scripts are provided in the `scripts/` directory:

| Script | Purpose |
|--------|---------|
| `scripts/publish-opensearch-libs.sh <path>` | Publishes `opensearch-metadata` and transitive deps to Maven Local |
| `scripts/build.sh` | Builds the fat JAR |
| `scripts/start-server.sh [options]` | Starts the REST server with optional `--port`, `--region`, `--endpoint` flags |

```bash
# Full workflow
./scripts/publish-opensearch-libs.sh /path/to/OpenSearch
./scripts/build.sh
./scripts/start-server.sh --region us-west-2
```

## AWS Credentials

For S3 access, the application uses the AWS SDK v2 default credential provider chain, which checks the following sources in order:

1. Environment variables (`AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`)
2. AWS credentials file (`~/.aws/credentials`)
3. IAM instance profile (EC2, ECS, Lambda)
4. Web identity tokens (EKS)

Refer to the [AWS SDK documentation](https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/credentials-chain.html) for full details.

## Known Limitations

### Fields Not Available in Standalone Mode

The following fields are **empty** when reading metadata outside of a running OpenSearch cluster:

| Field | Reason |
|-------|--------|
| `rolloverInfos` | Requires `NamedXContentRegistry` with registered `Condition<?>` parsers, which are only available in the server module |
| `customData` | Requires the server-side `DiffableStringMap` parser, which is not included in `libs/metadata` |

All other fields — including aliases, mappings, settings, state, versions, primary terms, in-sync allocation IDs, and routing information — are fully available.

### Per-Request Resource Creation

Each metadata read request creates a new `MetadataSource` instance and, for S3 paths, a new `S3Client`. This design is simple and stateless but is not optimized for high-concurrency or high-throughput scenarios. For production workloads with many concurrent requests, consider adding connection pooling or a shared `S3Client` instance.

### Storage Backends

Currently only Amazon S3 is supported. The `MetadataSource` interface is designed to be extensible — additional remote storage backends (Azure Blob Storage, Google Cloud Storage, etc.) can be added by implementing the interface and registering the new source in the factory method.

## Dependencies

| Dependency | Purpose |
|-----------|---------|
| `opensearch-metadata` | Core metadata models and reader |
| `opensearch-common` | Common OpenSearch utilities (transitive) |
| `opensearch-core` | Core OpenSearch types (transitive) |
| `opensearch-x-content` | Content parsing (transitive) |
| `opensearch-compress` | DEFLATE compression support (transitive) |
| AWS SDK v2 (S3, Auth) | S3 access and authentication |
| Javalin | Lightweight HTTP server |
| Jackson | JSON serialization |
| SLF4J | Logging facade |

## License

This project is licensed under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).
