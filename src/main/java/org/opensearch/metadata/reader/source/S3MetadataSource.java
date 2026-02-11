/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader.source;

import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.model.CommonPrefix;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * MetadataSource implementation for reading from Amazon S3.
 * <p>
 * Uses AWS SDK v2 with DefaultCredentialsProvider, which supports:
 * <ul>
 *   <li>Environment variables (AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY)</li>
 *   <li>AWS credentials file (~/.aws/credentials)</li>
 *   <li>IAM roles (EC2, ECS, Lambda)</li>
 *   <li>Web identity tokens (EKS)</li>
 * </ul>
 */
public class S3MetadataSource implements MetadataSource {

    private static final Pattern S3_URI_PATTERN = Pattern.compile("^s3://([^/]+)/(.+)$");
    private static final Pattern S3_URI_PREFIX_PATTERN = Pattern.compile("^s3://([^/]+)/?(.*)$");

    private final S3Client s3Client;

    /**
     * Creates an S3MetadataSource with default credentials and auto-detected region.
     */
    public S3MetadataSource() {
        this(null, null);
    }

    /**
     * Creates an S3MetadataSource with the specified region.
     *
     * @param region AWS region (e.g., "us-west-2"), or null for auto-detect
     */
    public S3MetadataSource(String region) {
        this(region, null);
    }

    /**
     * Creates an S3MetadataSource with the specified region and endpoint.
     *
     * @param region   AWS region (e.g., "us-west-2"), or null for auto-detect
     * @param endpoint custom S3 endpoint URL (for MinIO, LocalStack, etc.), or null for AWS
     */
    public S3MetadataSource(String region, String endpoint) {
        S3ClientBuilder builder = S3Client.builder()
            .credentialsProvider(DefaultCredentialsProvider.create());

        if (region != null && !region.isEmpty()) {
            builder.region(Region.of(region));
        }

        if (endpoint != null && !endpoint.isEmpty()) {
            builder.endpointOverride(URI.create(endpoint));
            builder.forcePathStyle(true);
        }

        this.s3Client = builder.build();
    }

    @Override
    public InputStream readMetadata(String path) throws IOException {
        S3Uri s3Uri = parseS3Uri(path);

        GetObjectRequest request = GetObjectRequest.builder()
            .bucket(s3Uri.bucket())
            .key(s3Uri.key())
            .build();

        try {
            return s3Client.getObject(request);
        } catch (Exception e) {
            throw new IOException("Failed to read from S3: " + path, e);
        }
    }

    @Override
    public List<String> listObjects(String prefix) throws IOException {
        Matcher matcher = S3_URI_PREFIX_PATTERN.matcher(prefix);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Invalid S3 URI: " + prefix);
        }
        String bucket = matcher.group(1);
        String keyPrefix = matcher.group(2);

        ListObjectsV2Request request = ListObjectsV2Request.builder()
            .bucket(bucket)
            .prefix(keyPrefix.isEmpty() ? null : keyPrefix)
            .delimiter("/")
            .build();

        try {
            List<String> results = new ArrayList<>();
            ListObjectsV2Response response = s3Client.listObjectsV2(request);
            for (CommonPrefix cp : response.commonPrefixes()) {
                results.add("s3://" + bucket + "/" + cp.prefix());
            }
            for (S3Object obj : response.contents()) {
                results.add("s3://" + bucket + "/" + obj.key());
            }
            return results;
        } catch (Exception e) {
            throw new IOException("Failed to list objects at: " + prefix, e);
        }
    }

    @Override
    public void close() {
        if (s3Client != null) {
            s3Client.close();
        }
    }

    /**
     * Parses an S3 URI into bucket and key components.
     *
     * @param uri the S3 URI (e.g., "s3://bucket/path/to/object")
     * @return parsed S3Uri with bucket and key
     * @throws IllegalArgumentException if the URI is invalid
     */
    private S3Uri parseS3Uri(String uri) {
        Matcher matcher = S3_URI_PATTERN.matcher(uri);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Invalid S3 URI: " + uri + ". Expected format: s3://bucket/key");
        }
        return new S3Uri(matcher.group(1), matcher.group(2));
    }

    /**
     * Value object for S3 URI components.
     */
    private record S3Uri(String bucket, String key) {}
}
