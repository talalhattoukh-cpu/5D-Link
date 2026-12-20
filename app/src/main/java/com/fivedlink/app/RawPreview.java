package com.fivedlink.app;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;

final class RawPreview {
    private RawPreview() {
    }

    static void extract(File raw, File destination) throws IOException {
        byte[] jpeg = readPrimaryJpeg(raw);
        if (jpeg == null) {
            jpeg = new ExifInterface(raw).getThumbnailBytes();
        }
        if (!isJpeg(jpeg)) {
            throw new IOException("No embedded JPEG found. Choose JPEG or RAW+JPEG for full-size previews.");
        }
        Files.write(destination.toPath(), jpeg);
        int orientation;
        try {
            orientation = new ExifInterface(raw).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0);
        } catch (IOException | RuntimeException unavailable) {
            return; // Retain usable embedded JPEG metadata if the RAW orientation cannot be read.
        }
        JpegOrientation.apply(destination, orientation);
    }

    private static byte[] readPrimaryJpeg(File raw) throws IOException {
        try (RandomAccessFile input = new RandomAccessFile(raw, "r")) {
            long fileSize = input.length();
            if (fileSize < 16) {
                return null;
            }
            int byteOrder = input.readUnsignedShort();
            if (byteOrder != 0x4949 && byteOrder != 0x4d4d) {
                return null;
            }
            boolean littleEndian = byteOrder == 0x4949;
            if (readShort(input, littleEndian) != 42) {
                return null;
            }
            long firstDirectory = readInt(input, littleEndian);
            if (input.readUnsignedShort() != 0x4352 || input.readUnsignedByte() != 2
                    || firstDirectory < 16 || firstDirectory > fileSize - 2) {
                return null;
            }
            input.seek(firstDirectory);
            int entries = readShort(input, littleEndian);
            if (entries * 12L > fileSize - input.getFilePointer()) {
                return null;
            }
            long offset = 0;
            long length = 0;
            for (int i = 0; i < entries; i++) {
                int tag = readShort(input, littleEndian);
                int type = readShort(input, littleEndian);
                long count = readInt(input, littleEndian);
                long value = readInt(input, littleEndian);
                if (type == 4 && count == 1) {
                    if (tag == 0x111) { // StripOffsets
                        offset = value;
                    } else if (tag == 0x117) { // StripByteCounts
                        length = value;
                    }
                }
            }
            if (offset < 16 || length < 4 || length > Integer.MAX_VALUE || offset > fileSize - length) {
                return null;
            }
            input.seek(offset);
            if (input.readUnsignedShort() != 0xffd8) {
                return null;
            }
            input.seek(offset);
            byte[] jpeg = new byte[(int) length];
            input.readFully(jpeg);
            return jpeg;
        }
    }

    private static int readShort(RandomAccessFile input, boolean littleEndian) throws IOException {
        short value = input.readShort();
        return Short.toUnsignedInt(littleEndian ? Short.reverseBytes(value) : value);
    }

    private static long readInt(RandomAccessFile input, boolean littleEndian) throws IOException {
        int value = input.readInt();
        return Integer.toUnsignedLong(littleEndian ? Integer.reverseBytes(value) : value);
    }

    private static boolean isJpeg(byte[] bytes) {
        return bytes != null && bytes.length >= 4 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8;
    }
}
