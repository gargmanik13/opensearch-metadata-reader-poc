/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.metadata.reader.compress;

import org.opensearch.core.common.bytes.BytesArray;
import org.opensearch.core.common.bytes.BytesReference;
import org.opensearch.core.compress.Compressor;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import java.util.zip.InflaterOutputStream;

/**
 * Simple DEFLATE compressor for the standalone metadata reader.
 * This is a simplified version that matches the OpenSearch DeflateCompressor format.
 */
public class SimpleDeflateCompressor implements Compressor {

    // Header bytes used by OpenSearch's DeflateCompressor
    private static final byte[] HEADER = new byte[] { 'D', 'F', 'L', '\0' };
    
    // Compression level - matches OpenSearch's DeflateCompressor
    private static final int LEVEL = 3;
    
    // Buffer size for streaming operations
    private static final int BUFFER_SIZE = 4096;

    @Override
    public boolean isCompressed(BytesReference bytes) {
        if (bytes.length() < HEADER.length) {
            return false;
        }
        for (int i = 0; i < HEADER.length; i++) {
            if (bytes.get(i) != HEADER[i]) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int headerLength() {
        return HEADER.length;
    }

    @Override
    public InputStream threadLocalInputStream(InputStream in) throws IOException {
        // Skip the header
        byte[] headerBytes = new byte[HEADER.length];
        int read = in.read(headerBytes);
        if (read != HEADER.length) {
            throw new IOException("Invalid compressed data: missing header");
        }
        return new BufferedInputStream(new InflaterInputStream(in, new Inflater(true), BUFFER_SIZE), BUFFER_SIZE);
    }

    @Override
    public OutputStream threadLocalOutputStream(OutputStream out) throws IOException {
        // Write the header
        out.write(HEADER);
        return new BufferedOutputStream(new DeflaterOutputStream(out, new Deflater(LEVEL, true), BUFFER_SIZE, true), BUFFER_SIZE);
    }

    @Override
    public BytesReference uncompress(BytesReference bytesReference) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        Inflater inflater = new Inflater(true);
        try (InflaterOutputStream ios = new InflaterOutputStream(buffer, inflater)) {
            byte[] compressed = BytesReference.toBytes(bytesReference);
            ios.write(compressed, HEADER.length, compressed.length - HEADER.length);
        } finally {
            inflater.end();
        }
        return new BytesArray(buffer.toByteArray());
    }

    @Override
    public BytesReference compress(BytesReference bytesReference) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        buffer.write(HEADER);
        Deflater deflater = new Deflater(LEVEL, true);
        try (DeflaterOutputStream dos = new DeflaterOutputStream(buffer, deflater, true)) {
            byte[] uncompressed = BytesReference.toBytes(bytesReference);
            dos.write(uncompressed);
        } finally {
            deflater.end();
        }
        return new BytesArray(buffer.toByteArray());
    }
}
