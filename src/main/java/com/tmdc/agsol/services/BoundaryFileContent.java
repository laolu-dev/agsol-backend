package com.tmdc.agsol.services;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.io.JsonEOFException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

/**
 * Checks that a boundary file's contents match its extension by reading only small parts of
 * it: the first {@link #SAMPLE_BYTES}, plus for zips the index at the end. A 50 MB upload is
 * never loaded or parsed in full, and nothing in a zip is ever decompressed, so a zip bomb
 * costs nothing to check.
 */
final class BoundaryFileContent {
    static final int SAMPLE_BYTES = 64 * 1024;

    // A zip's central directory lists its files; a shapefile zip lists a handful
    private static final long MAX_CENTRAL_DIRECTORY_BYTES = 1024 * 1024;
    private static final int END_OF_DIRECTORY_SIGNATURE = 0x06054b50;
    private static final int END_OF_DIRECTORY_LENGTH = 22;
    private static final int DIRECTORY_ENTRY_SIGNATURE = 0x02014b50;
    private static final int DIRECTORY_ENTRY_LENGTH = 46;

    private static final JsonFactory JSON = new JsonFactory();

    private BoundaryFileContent() {
    }

    /** Reads part of the file being checked. */
    @FunctionalInterface
    interface Ranges {
        byte[] read(long from, int length);
    }

    /**
     * @param head the first min(size, SAMPLE_BYTES) bytes of the file
     * @param size the file's full size
     * @param ranges reads any other part of the file
     */
    static boolean matches(String extension, byte[] head, long size, Ranges ranges) {
        return switch (extension) {
            case "geojson", "json" -> isGeoJson(head, size);
            case "kml" -> isKml(head);
            case "zip" -> isZippedShapefile(head, size, ranges);
            default -> false;
        };
    }

    /**
     * A JSON object with a string "type" at the top level. When only the start of a large file
     * is sampled and "type" comes after it, a well-formed start is accepted.
     */
    static boolean isGeoJson(byte[] head, long size) {
        boolean truncated = size > head.length;
        try (JsonParser parser = JSON.createParser(head)) {
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                return false;
            }
            while (parser.nextToken() == JsonToken.FIELD_NAME) {
                String field = parser.currentName();
                JsonToken value = parser.nextToken();
                if ("type".equals(field)) {
                    return value == JsonToken.VALUE_STRING;
                }
                parser.skipChildren();
            }
            return false;
        } catch (JsonEOFException e) {
            return truncated;
        } catch (IOException e) {
            return false;
        }
    }

    static boolean isKml(byte[] head) {
        String start = new String(head, 0, Math.min(head.length, 2048), StandardCharsets.UTF_8);
        return start.toLowerCase(Locale.ROOT).contains("<kml");
    }

    /** A zip whose central directory lists a .shp file. */
    static boolean isZippedShapefile(byte[] head, long size, Ranges ranges) {
        if (size < END_OF_DIRECTORY_LENGTH) {
            return false;
        }
        long tailStart = Math.max(0, size - SAMPLE_BYTES);
        byte[] tail = tailStart == 0 && head.length == size ? head : ranges.read(tailStart, (int) (size - tailStart));

        // The end-of-directory record is the last 22 bytes, unless followed by a zip comment
        int end = -1;
        for (int i = tail.length - END_OF_DIRECTORY_LENGTH; i >= 0; i--) {
            if (intAt(tail, i) == END_OF_DIRECTORY_SIGNATURE) {
                end = i;
                break;
            }
        }
        if (end < 0) {
            return false;
        }

        int entries = shortAt(tail, end + 10);
        long directorySize = intAt(tail, end + 12) & 0xFFFFFFFFL;
        long directoryStart = intAt(tail, end + 16) & 0xFFFFFFFFL;
        if (directorySize > MAX_CENTRAL_DIRECTORY_BYTES || directoryStart + directorySize > tailStart + end) {
            return false;
        }

        byte[] directory = directoryStart >= tailStart
                ? Arrays.copyOfRange(tail, (int) (directoryStart - tailStart),
                        (int) (directoryStart - tailStart + directorySize))
                : ranges.read(directoryStart, (int) directorySize);

        int position = 0;
        for (int i = 0; i < entries; i++) {
            if (position + DIRECTORY_ENTRY_LENGTH > directory.length
                    || intAt(directory, position) != DIRECTORY_ENTRY_SIGNATURE) {
                return false;
            }
            int nameLength = shortAt(directory, position + 28);
            int extraLength = shortAt(directory, position + 30);
            int commentLength = shortAt(directory, position + 32);
            int nameStart = position + DIRECTORY_ENTRY_LENGTH;
            if (nameStart + nameLength > directory.length) {
                return false;
            }
            String name = new String(directory, nameStart, nameLength, StandardCharsets.UTF_8);
            if (name.toLowerCase(Locale.ROOT).endsWith(".shp")) {
                return true;
            }
            position = nameStart + nameLength + extraLength + commentLength;
        }
        return false;
    }

    // Zip numbers are little-endian
    private static int shortAt(byte[] bytes, int at) {
        return (bytes[at] & 0xFF) | (bytes[at + 1] & 0xFF) << 8;
    }

    private static int intAt(byte[] bytes, int at) {
        return shortAt(bytes, at) | shortAt(bytes, at + 2) << 16;
    }
}
