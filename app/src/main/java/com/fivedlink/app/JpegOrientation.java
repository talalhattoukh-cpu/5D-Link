package com.fivedlink.app;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;

/** Set preview orientation without moving existing TIFF data or recompressing pixels. */
final class JpegOrientation {
    private JpegOrientation() { }

    static void apply(File jpeg, int orientation) throws IOException {
        if (orientation < 1 || orientation > 8) return;
        File copy = File.createTempFile("oriented-preview-", ".jpg", jpeg.getParentFile());
        try {
            JpegGeotag.rewriteExif(jpeg, copy, original -> directory(original, orientation));
            Files.move(copy.toPath(), jpeg.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            copy.delete();
        }
    }

    private static byte[] directory(byte[] original, int orientation) throws IOException {
        if (original.length < 14 || !((original[0] == 'I' && original[1] == 'I')
                || (original[0] == 'M' && original[1] == 'M'))) throw new IOException("Invalid preview EXIF");
        ByteOrder order = original[0] == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
        ByteBuffer old = ByteBuffer.wrap(original).order(order);
        int root = old.getInt(4);
        if (old.getShort(2) != 42 || root < 8 || root > original.length - 6) throw new IOException("Invalid preview IFD");
        int count = Short.toUnsignedInt(old.getShort(root));
        int next = root + 2 + count * 12;
        if (next > original.length - 4) throw new IOException("Truncated preview IFD");
        Map<Integer, byte[]> entries = new TreeMap<>();
        for (int pos = root + 2; pos < next; pos += 12) {
            int tag = Short.toUnsignedInt(old.getShort(pos));
            byte[] entry = new byte[12];
            System.arraycopy(original, pos, entry, 0, 12);
            entries.put(tag, entry);
        }
        entries.put(0x112, ByteBuffer.allocate(12).order(order).putShort((short)0x112)
                .putShort((short)3).putInt(1).putShort((short)orientation).putShort((short)0).array());
        int newRoot = (original.length + 1) & ~1;
        int length = newRoot + 2 + entries.size() * 12 + 4;
        if (length > 65527) throw new IOException("Insufficient EXIF space for preview orientation");
        ByteBuffer result = ByteBuffer.allocate(length).order(order);
        result.put(original).putInt(4, newRoot);
        result.position(newRoot);
        result.putShort((short) entries.size());
        for (byte[] entry : entries.values()) result.put(entry);
        result.putInt(old.getInt(next));
        return result.array();
    }
}
