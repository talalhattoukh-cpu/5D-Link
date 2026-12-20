package com.fivedlink.app;

import org.xmlpull.v1.XmlSerializer;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

/** Standard EXIF Artist/Copyright and Unicode IPTC Core/Dublin Core XMP. */
final class PhotographerProfile {
    private static final String RDF = "http://www.w3.org/1999/02/22-rdf-syntax-ns#";
    private static final String DC = "http://purl.org/dc/elements/1.1/";
    static final String IPTC = "http://iptc.org/std/Iptc4xmpCore/1.0/xmlns/";
    final String name, copyright, email, phone, website;

    PhotographerProfile(String name, String copyright, String email, String phone, String website) {
        this.name = name.trim();
        this.copyright = copyright.trim();
        this.email = email.trim();
        this.phone = phone.trim();
        this.website = website.trim();
    }

    boolean isEmpty() {
        return name.isEmpty() && copyright.isEmpty() && email.isEmpty() && phone.isEmpty() && website.isEmpty();
    }

    void writeCopy(File source, File destination, File cache) throws IOException {
        File exif = File.createTempFile("photographer-exif-", ".jpg", cache);
        try {
            JpegGeotag.rewriteExif(source, exif, this::addExif);
            JpegConditions.writeCopy(exif, destination, null, this);
        } finally {
            exif.delete();
        }
    }

    // Append a new root; retain original TIFF positions and all nested MakerNote offsets.
    private byte[] addExif(byte[] original) throws IOException {
        if (original.length < 14 || !((original[0] == 'I' && original[1] == 'I')
                || (original[0] == 'M' && original[1] == 'M'))) throw new IOException("Invalid EXIF header");
        ByteOrder order = original[0] == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
        ByteBuffer old = ByteBuffer.wrap(original).order(order);
        int root = old.getInt(4);
        if (old.getShort(2) != 42 || root < 8 || root > original.length - 6) throw new IOException("Invalid EXIF root");
        int count = Short.toUnsignedInt(old.getShort(root));
        int next = root + 2 + count * 12;
        if (next > original.length - 4) throw new IOException("Truncated EXIF directory");
        Map<Integer, byte[]> entries = new TreeMap<>();
        for (int pos = root + 2; pos < next; pos += 12) {
            byte[] entry = new byte[12];
            System.arraycopy(original, pos, entry, 0, 12);
            entries.put(Short.toUnsignedInt(old.getShort(pos)), entry);
        }
        Map<Integer, byte[]> strings = new TreeMap<>();
        prepare(entries, strings, 0x013b, name);
        prepare(entries, strings, 0x8298, copyright);
        int newRoot = (original.length + 1) & ~1;
        int data = newRoot + 2 + entries.size() * 12 + 4;
        int length = data;
        for (byte[] value : strings.values()) if (value.length > 4) length += value.length;
        if (length > 65527) throw new IOException("Insufficient EXIF space for photographer information");
        ByteBuffer result = ByteBuffer.allocate(length).order(order);
        result.put(original).putInt(4, newRoot);
        result.position(newRoot);
        result.putShort((short) entries.size());
        for (Map.Entry<Integer, byte[]> entry : entries.entrySet()) {
            byte[] value = strings.get(entry.getKey());
            if (value == null) result.put(entry.getValue());
            else {
                result.putShort(entry.getKey().shortValue()).putShort((short) 2).putInt(value.length);
                if (value.length <= 4) {
                    result.put(value);
                    for (int i = value.length; i < 4; i++) result.put((byte) 0);
                } else {
                    result.putInt(data);
                    System.arraycopy(value, 0, result.array(), data, value.length);
                    data += value.length;
                }
            }
        }
        result.putInt(old.getInt(next));
        return result.array();
    }

    private static void prepare(Map<Integer, byte[]> entries, Map<Integer, byte[]> strings, int tag, String value) {
        if (value.isEmpty()) return; // Blank fields preserve existing attribution.
        entries.remove(tag);
        // EXIF ASCII cannot represent Unicode. Do not leave a conflicting old EXIF author.
        if (StandardCharsets.US_ASCII.newEncoder().canEncode(value)) {
            entries.put(tag, new byte[12]);
            strings.put(tag, (value + "\0").getBytes(StandardCharsets.US_ASCII));
        }
    }

    boolean replaces(String namespace, String property) {
        if (DC.equals(namespace)) return (!name.isEmpty() && "creator".equals(property))
                || (!copyright.isEmpty() && "rights".equals(property));
        return IPTC.equals(namespace) && ((!email.isEmpty() && "CiEmailWork".equals(property))
                || (!phone.isEmpty() && "CiTelWork".equals(property))
                || (!website.isEmpty() && "CiUrlWork".equals(property)));
    }

    void writeXmp(XmlSerializer out, boolean contactExists) throws IOException {
        out.setPrefix("dc", DC);
        out.setPrefix("Iptc4xmpCore", IPTC);
        out.startTag(RDF, "Description").attribute(RDF, "about", "");
        if (!name.isEmpty()) {
            out.startTag(DC, "creator").startTag(RDF, "Seq");
            text(out, RDF, "li", name);
            out.endTag(RDF, "Seq").endTag(DC, "creator");
        }
        if (!copyright.isEmpty()) {
            out.startTag(DC, "rights").startTag(RDF, "Alt").startTag(RDF, "li");
            out.attribute("http://www.w3.org/XML/1998/namespace", "lang", "x-default");
            out.text(copyright).endTag(RDF, "li").endTag(RDF, "Alt").endTag(DC, "rights");
        }
        if (!contactExists && hasContact()) {
            out.startTag(IPTC, "CreatorContactInfo").attribute(RDF, "parseType", "Resource");
            writeContact(out);
            out.endTag(IPTC, "CreatorContactInfo");
        }
        out.endTag(RDF, "Description");
    }

    boolean hasContact() { return !email.isEmpty() || !phone.isEmpty() || !website.isEmpty(); }

    void writeContact(XmlSerializer out) throws IOException {
        if (!email.isEmpty()) text(out, IPTC, "CiEmailWork", email);
        if (!phone.isEmpty()) text(out, IPTC, "CiTelWork", phone);
        if (!website.isEmpty()) text(out, IPTC, "CiUrlWork", website);
    }

    private static void text(XmlSerializer out, String namespace, String key, String value) throws IOException {
        out.startTag(namespace, key).text(value).endTag(namespace, key);
    }
}
