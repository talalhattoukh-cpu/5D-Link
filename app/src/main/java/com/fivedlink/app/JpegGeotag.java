package com.fivedlink.app;

import android.location.Location;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class JpegGeotag {
    private static final byte[] EXIF = {'E', 'x', 'i', 'f', 0, 0};
    private static final int APP1 = 0xe1;
    private static final int GPS_POINTER = 0x8825;
    private static final int ENTRY_BYTES = 12;
    private static final int MAX_TIFF_BYTES = 65535 - 2 - EXIF.length;

    private JpegGeotag() { }

    static void writeCopy(File source, File destination, Location location, String address) throws IOException {
        rewriteExif(source, destination, original -> addGpsDirectory(original, location, address));
    }

    interface ExifEdit { byte[] apply(byte[] original) throws IOException; }

    static void rewriteExif(File source, File destination, ExifEdit edit) throws IOException {
        try (RandomAccessFile input = new RandomAccessFile(source, "r")) {
            if (input.readUnsignedShort() != 0xffd8) {
                throw new IOException("Invalid JPEG");
            }
            long start = 2;
            long end = 2;
            byte[] original = {'I', 'I', 42, 0, 8, 0, 0, 0, 0, 0, 0, 0, 0, 0};
            while (input.readUnsignedByte() == 0xff) {
                int marker = input.readUnsignedByte();
                while (marker == 0xff) {
                    marker = input.readUnsignedByte();
                }
                if (marker == 0xda || marker == 0xd9) {
                    break;
                }
                long segment = input.getFilePointer() - 2;
                int length = input.readUnsignedShort();
                long next = input.getFilePointer() + length - 2;
                if (length < 2 || next > input.length()) {
                    throw new IOException("Invalid JPEG segment size");
                }
                if (marker == APP1 && length >= 2 + EXIF.length) {
                    byte[] header = new byte[EXIF.length];
                    input.readFully(header);
                    if (Arrays.equals(header, EXIF)) {
                        start = segment;
                        end = next;
                        original = new byte[length - 2 - EXIF.length];
                        input.readFully(original);
                        break;
                    }
                }
                input.seek(next);
            }
            byte[] geotagged = edit.apply(original);
            try (DataOutputStream output = new DataOutputStream(new FileOutputStream(destination))) {
                input.seek(0);
                copyBytes(input, output, start);
                output.writeByte(0xff);
                output.writeByte(APP1);
                output.writeShort(2 + EXIF.length + geotagged.length);
                output.write(EXIF);
                output.write(geotagged);
                input.seek(end);
                copyBytes(input, output, input.length() - end);
            }
        }
    }

    // Keep original TIFF offsets intact, including the offsets used inside Canon MakerNotes.
    // Append a replacement root directory and GPS directory, then repoint the TIFF header.
    private static byte[] addGpsDirectory(byte[] original, Location location, String address) throws IOException {
        if (original.length < 14 || !((original[0] == 'I' && original[1] == 'I')
                || (original[0] == 'M' && original[1] == 'M'))) {
            throw new IOException("Invalid EXIF header");
        }
        ByteOrder order = original[0] == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
        ByteBuffer existing = ByteBuffer.wrap(original).order(order);
        int root = existing.getInt(4);
        if (existing.getShort(2) != 42 || root < 8 || root > original.length - 6) {
            throw new IOException("Invalid EXIF root directory");
        }
        int entries = Short.toUnsignedInt(existing.getShort(root));
        int nextDirectory = root + 2 + entries * ENTRY_BYTES;
        if (nextDirectory > original.length - 4) {
            throw new IOException("Truncated EXIF root directory");
        }
        int gpsSlot = root + 2;
        while (gpsSlot < nextDirectory && Short.toUnsignedInt(existing.getShort(gpsSlot)) < GPS_POINTER) {
            gpsSlot += ENTRY_BYTES;
        }
        boolean replacesGps = gpsSlot < nextDirectory
                && Short.toUnsignedInt(existing.getShort(gpsSlot)) == GPS_POINTER;
        int newRoot = (original.length + 1) & ~1;
        int newEntries = replacesGps ? entries : entries + 1;
        int gps = newRoot + 2 + newEntries * ENTRY_BYTES + 4;
        byte[] area = address == null ? null : encodeAddress(address, order);
        int gpsEntries = area == null ? 5 : 6;
        int coordinates = gps + 2 + gpsEntries * ENTRY_BYTES + 4;
        int length = coordinates + 48 + (area == null ? 0 : area.length);
        if (length > MAX_TIFF_BYTES) {
            throw new IOException("EXIF segment has insufficient space for geotagging");
        }
        ByteBuffer result = ByteBuffer.allocate(length).order(order);
        result.put(original);
        result.putInt(4, newRoot);
        result.position(newRoot);
        result.putShort((short) newEntries);
        result.put(original, root + 2, gpsSlot - root - 2);
        entry(result, GPS_POINTER, 4, 1).putInt(gps);
        int remaining = gpsSlot + (replacesGps ? ENTRY_BYTES : 0);
        result.put(original, remaining, nextDirectory + 4 - remaining);
        result.putShort((short) gpsEntries);
        entry(result, 0, 1, 4).put(new byte[]{2, 3, 0, 0});
        reference(result, 1, location.getLatitude(), 'N', 'S');
        entry(result, 2, 5, 3).putInt(coordinates);
        reference(result, 3, location.getLongitude(), 'E', 'W');
        entry(result, 4, 5, 3).putInt(coordinates + 24);
        if (area != null) {
            entry(result, 28, 7, area.length).putInt(coordinates + 48);
        }
        result.putInt(0);
        degrees(result, location.getLatitude());
        degrees(result, location.getLongitude());
        if (area != null) {
            result.put(area);
        }
        return result.array();
    }

    private static ByteBuffer entry(ByteBuffer result, int tag, int format, int count) {
        return result.putShort((short) tag).putShort((short) format).putInt(count);
    }

    private static void reference(ByteBuffer result, int tag, double value, char positive, char negative) {
        entry(result, tag, 2, 2).put((byte) (value < 0 ? negative : positive)).put(new byte[3]);
    }

    private static void degrees(ByteBuffer result, double value) {
        long millionthSeconds = Math.round(Math.abs(value) * 3600 * 1_000_000);
        result.putInt((int) (millionthSeconds / 3_600_000_000L)).putInt(1);
        result.putInt((int) (millionthSeconds / 60_000_000 % 60)).putInt(1);
        result.putInt((int) (millionthSeconds % 60_000_000)).putInt(1_000_000);
    }

    private static byte[] encodeAddress(String address, ByteOrder order) {
        if (StandardCharsets.US_ASCII.newEncoder().canEncode(address)) {
            return ("ASCII\0\0\0" + address + "\0").getBytes(StandardCharsets.US_ASCII);
        }
        byte[] text = (address + "\0").getBytes(order == ByteOrder.LITTLE_ENDIAN
                ? StandardCharsets.UTF_16LE : StandardCharsets.UTF_16BE);
        return ByteBuffer.allocate(8 + text.length)
                .put("UNICODE\0".getBytes(StandardCharsets.US_ASCII)).put(text).array();
    }

    private static void copyBytes(RandomAccessFile source, DataOutputStream destination, long bytes) throws IOException {
        byte[] buffer = new byte[16 * 1024];
        while (bytes > 0) {
            int count = (int) Math.min(bytes, buffer.length);
            source.readFully(buffer, 0, count);
            destination.write(buffer, 0, count);
            bytes -= count;
        }
    }
}
