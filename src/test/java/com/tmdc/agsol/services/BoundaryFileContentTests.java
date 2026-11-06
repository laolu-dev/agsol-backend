package com.tmdc.agsol.services;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.tmdc.agsol.services.BoundaryFileContent.SAMPLE_BYTES;
import static org.assertj.core.api.Assertions.assertThat;

class BoundaryFileContentTests {

    /** Checks a whole file the way the service does: a head sample plus ranged reads, counting bytes read. */
    private static boolean check(String extension, byte[] file, AtomicLong bytesRead) {
        byte[] head = Arrays.copyOf(file, Math.min(file.length, SAMPLE_BYTES));
        bytesRead.addAndGet(head.length);
        return BoundaryFileContent.matches(extension, head, file.length, (from, length) -> {
            bytesRead.addAndGet(length);
            return Arrays.copyOfRange(file, (int) from, (int) from + length);
        });
    }

    private static boolean check(String extension, byte[] file) {
        return check(extension, file, new AtomicLong());
    }

    private static byte[] zip(int method, String... names) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String name : names) {
                byte[] data = name.getBytes(StandardCharsets.UTF_8);
                ZipEntry entry = new ZipEntry(name);
                entry.setMethod(method);
                if (method == ZipEntry.STORED) {
                    CRC32 crc = new CRC32();
                    crc.update(data);
                    entry.setSize(data.length);
                    entry.setCrc(crc.getValue());
                }
                zip.putNextEntry(entry);
                zip.write(data);
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    @Test
    void geojsonNeedsATopLevelStringType() {
        assertThat(check("geojson", "{\"features\":[{\"type\":\"x\"}],\"type\":\"FeatureCollection\"}".getBytes())).isTrue();
        assertThat(check("geojson", "{\"type\":{\"nested\":true}}".getBytes())).isFalse();
        assertThat(check("geojson", "{\"features\":[{\"type\":\"x\"}]}".getBytes())).isFalse();
        assertThat(check("geojson", "[1,2]".getBytes())).isFalse();
        assertThat(check("geojson", "not json".getBytes())).isFalse();
        // Cut off: a complete small file that ends early is broken
        assertThat(check("geojson", "{\"features\":[".getBytes())).isFalse();
    }

    @Test
    void largeGeojsonIsCheckedFromItsStartOnly() {
        StringBuilder json = new StringBuilder("{\"features\":[");
        while (json.length() < 5 * SAMPLE_BYTES) {
            json.append("{\"type\":\"Feature\",\"geometry\":null},");
        }
        json.append("{}],\"type\":\"FeatureCollection\"}");
        byte[] file = json.toString().getBytes();

        AtomicLong read = new AtomicLong();
        assertThat(check("geojson", file, read)).isTrue();
        assertThat(read.get()).isEqualTo(SAMPLE_BYTES);

        byte[] broken = file.clone();
        broken[100] = '#';
        assertThat(check("geojson", broken)).isFalse();
    }

    @Test
    void kmlIsRecognisedByItsRootElement() {
        assertThat(check("kml", "<?xml version=\"1.0\"?><kml xmlns=\"x\"></kml>".getBytes())).isTrue();
        assertThat(check("kml", "<gpx></gpx>".getBytes())).isFalse();
    }

    @Test
    void zipMustListAShapefile() throws IOException {
        assertThat(check("zip", zip(ZipEntry.DEFLATED, "field.dbf", "field.shx", "Field.SHP"))).isTrue();
        assertThat(check("zip", zip(ZipEntry.STORED, "field.shp"))).isTrue();
        assertThat(check("zip", zip(ZipEntry.DEFLATED, "readme.txt"))).isFalse();
        assertThat(check("zip", "PK not really a zip".getBytes())).isFalse();
        assertThat(check("zip", new byte[0])).isFalse();
    }

    @Test
    void largeZipIsCheckedFromItsIndexWithoutDecompressing() throws IOException {
        // 2 MB of random (incompressible) data, then the shapefile parts
        byte[] noise = new byte[2 * 1024 * 1024];
        new Random(1).nextBytes(noise);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("imagery.tif"));
            zip.write(noise);
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("field.shp"));
            zip.write(new byte[100]);
            zip.closeEntry();
            zip.setComment("made by a test");
        }
        byte[] file = bytes.toByteArray();

        AtomicLong read = new AtomicLong();
        assertThat(check("zip", file, read)).isTrue();
        assertThat(read.get()).isLessThanOrEqualTo(2L * SAMPLE_BYTES);
    }

    @Test
    void zipWhoseIndexIsLargerThanTheSampleIsReadSeparately() throws IOException {
        String[] names = new String[3000];
        for (int i = 0; i < names.length - 1; i++) {
            names[i] = "parts/part-number-" + i + ".dbf";
        }
        names[names.length - 1] = "field.shp";
        byte[] file = zip(ZipEntry.STORED, names);
        assertThat(file.length).isGreaterThan(2 * SAMPLE_BYTES);

        assertThat(check("zip", file)).isTrue();
    }

    @Test
    void zipBombIsCheckedWithoutInflatingIt() throws IOException {
        // About 100 MB of zeros compresses to roughly 100 KB; inflating it would take time and memory
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("zeros.bin"));
            byte[] zeros = new byte[1024 * 1024];
            for (int i = 0; i < 100; i++) {
                zip.write(zeros);
            }
            zip.closeEntry();
        }

        AtomicLong read = new AtomicLong();
        assertThat(check("zip", bytes.toByteArray(), read)).isFalse();
        assertThat(read.get()).isLessThanOrEqualTo(2L * SAMPLE_BYTES);
    }
}
