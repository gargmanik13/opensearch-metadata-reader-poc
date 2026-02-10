/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader.rest;

import org.junit.Test;
import org.opensearch.metadata.index.model.IndexMetadataModel;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

/**
 * Tests for {@link RestTestBase} helper methods.
 * Validates that the test fixture generators produce valid objects.
 */
public class RestTestBaseTests extends RestTestBase {

    @Test
    public void testRandomIndexMetadataNotNull() {
        IndexMetadataModel model = randomIndexMetadata();
        assertThat(model, is(notNullValue()));
        assertThat(model.index(), is(notNullValue()));
        assertThat(model.index().length(), greaterThan(0));
    }

    @Test
    public void testMinimalIndexMetadataNotNull() {
        IndexMetadataModel model = minimalIndexMetadata();
        assertThat(model, is(notNullValue()));
        assertThat(model.index(), startsWith("minimal-"));
    }

    @Test
    public void testRandomSettingsNotNull() {
        var settings = randomSettings();
        assertThat(settings, is(notNullValue()));
        assertThat(settings.getSettings(), is(notNullValue()));
    }
}
