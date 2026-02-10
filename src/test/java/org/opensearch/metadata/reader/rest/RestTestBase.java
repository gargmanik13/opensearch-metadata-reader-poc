/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader.rest;

import com.carrotsearch.randomizedtesting.RandomizedTest;

import org.opensearch.metadata.index.model.AliasMetadataModel;
import org.opensearch.metadata.index.model.IndexMetadataModel;
import org.opensearch.metadata.settings.SettingsModel;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Base class for REST framework tests.
 * <p>
 * Extends {@link RandomizedTest} from the randomizedtesting framework to provide
 * random data generation methods ({@code randomAsciiOfLength()}, {@code randomInt()},
 * {@code randomBoolean()}, etc.) for building test fixtures.
 * <p>
 * Provides helper methods for constructing random {@link IndexMetadataModel} instances
 * and related model objects used across property-based and unit tests.
 */
public abstract class RestTestBase extends RandomizedTest {

    /**
     * Builds a random {@link IndexMetadataModel} with all fields populated.
     * Uses randomizedtesting's built-in random generators for field values.
     *
     * @return a randomly generated IndexMetadataModel
     */
    protected static IndexMetadataModel randomIndexMetadata() {
        return randomIndexMetadataBuilder().build();
    }

    /**
     * Builds a random {@link IndexMetadataModel.Builder} with all fields populated.
     * Callers can further customize the builder before calling {@code build()}.
     *
     * @return a randomly configured IndexMetadataModel.Builder
     */
    protected static IndexMetadataModel.Builder randomIndexMetadataBuilder() {
        String indexName = "index-" + randomAsciiOfLength(randomIntBetween(3, 20));

        IndexMetadataModel.Builder builder = new IndexMetadataModel.Builder(indexName)
            .version(randomNonNegativeLong())
            .mappingVersion(randomNonNegativeLong())
            .settingsVersion(randomNonNegativeLong())
            .aliasesVersion(randomNonNegativeLong())
            .routingNumShards(randomIntBetween(1, 1024))
            .state((byte) randomIntBetween(0, 1))
            .primaryTerms(randomPrimaryTerms())
            .system(randomBoolean());

        // Add random settings
        builder.settings(randomSettings());

        // Add random aliases (0 to 5)
        int aliasCount = randomIntBetween(0, 5);
        for (int i = 0; i < aliasCount; i++) {
            builder.putAlias(randomAlias());
        }

        // Add random in-sync allocation IDs (0 to 3 shards)
        int shardCount = randomIntBetween(0, 3);
        for (int i = 0; i < shardCount; i++) {
            builder.putInSyncAllocationIds(i, randomAllocationIds());
        }

        // Optionally set ingestion paused
        if (randomBoolean()) {
            builder.ingestionPaused(randomBoolean());
        }

        return builder;
    }

    /**
     * Builds a minimal {@link IndexMetadataModel} with only required fields.
     * Useful for testing null/empty field omission behavior.
     *
     * @return a minimal IndexMetadataModel
     */
    protected static IndexMetadataModel minimalIndexMetadata() {
        String indexName = "minimal-" + randomAsciiOfLength(5);
        return new IndexMetadataModel.Builder(indexName)
            .routingNumShards(1)
            .primaryTerms(new long[]{1})
            .build();
    }

    /**
     * Builds a random {@link AliasMetadataModel} with optional fields.
     *
     * @return a randomly generated AliasMetadataModel
     */
    protected static AliasMetadataModel randomAlias() {
        String aliasName = "alias-" + randomAsciiOfLength(randomIntBetween(3, 15));
        AliasMetadataModel.Builder builder = new AliasMetadataModel.Builder(aliasName);

        if (randomBoolean()) {
            builder.indexRouting(randomAsciiOfLength(5));
        }
        if (randomBoolean()) {
            builder.searchRouting(randomAsciiOfLength(5));
        }
        if (randomBoolean()) {
            builder.writeIndex(randomBoolean());
        }
        if (randomBoolean()) {
            builder.isHidden(randomBoolean());
        }

        return builder.build();
    }

    /**
     * Builds a random {@link SettingsModel} with typical index settings.
     *
     * @return a randomly generated SettingsModel
     */
    protected static SettingsModel randomSettings() {
        Map<String, Object> settings = new HashMap<>();
        settings.put("index.number_of_shards", String.valueOf(randomIntBetween(1, 10)));
        settings.put("index.number_of_replicas", String.valueOf(randomIntBetween(0, 5)));

        if (randomBoolean()) {
            settings.put("index.refresh_interval", randomIntBetween(1, 60) + "s");
        }
        if (randomBoolean()) {
            settings.put("index.codec", randomFrom("default", "best_compression", "zstd"));
        }
        if (randomBoolean()) {
            settings.put("index.uuid", randomAsciiOfLength(22));
        }

        return new SettingsModel(settings);
    }

    /**
     * Generates random primary terms array.
     *
     * @return an array of random non-negative primary terms
     */
    protected static long[] randomPrimaryTerms() {
        int count = randomIntBetween(1, 5);
        long[] terms = new long[count];
        for (int i = 0; i < count; i++) {
            terms[i] = randomNonNegativeLong();
        }
        return terms;
    }

    /**
     * Generates a random set of allocation IDs for a shard.
     *
     * @return a set of random allocation ID strings
     */
    protected static Set<String> randomAllocationIds() {
        int count = randomIntBetween(1, 3);
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < count; i++) {
            ids.add(randomAsciiOfLength(22));
        }
        return ids;
    }

    /**
     * Returns a random non-negative long value.
     * Uses randomizedtesting's randomLong() and ensures non-negative result.
     *
     * @return a non-negative long
     */
    protected static long randomNonNegativeLong() {
        long value = randomLong();
        return value == Long.MIN_VALUE ? 0 : Math.abs(value);
    }

    /**
     * Randomly selects one element from the provided values.
     *
     * @param values the values to choose from
     * @param <T> the type of the values
     * @return a randomly selected value
     */
    @SafeVarargs
    public static <T> T randomFrom(T... values) {
        return values[randomIntBetween(0, values.length - 1)];
    }
}
