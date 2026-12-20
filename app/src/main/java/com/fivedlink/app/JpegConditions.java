package com.fivedlink.app;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlSerializer;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class JpegConditions {
    private static final byte[] XMP = "http://ns.adobe.com/xap/1.0/\0".getBytes(StandardCharsets.US_ASCII);
    private static final String RDF = "http://www.w3.org/1999/02/22-rdf-syntax-ns#";
    private static final String CONDITIONS = "https://github.com/talalhattoukh-cpu/5D-Link/ns/conditions/1.0/";
    private static final String PROPERTY = "ConditionsReport";

    private JpegConditions() { }

    static void writeCopy(File source, File destination, String report) throws IOException {
        try (RandomAccessFile input = new RandomAccessFile(source, "r")) {
            if (input.readUnsignedShort() != 0xffd8) {
                throw new IOException("Invalid JPEG");
            }
            long start = 2;
            long end = 2;
            String existing = null;
            while (input.readUnsignedByte() == 0xff) {
                int marker = input.readUnsignedByte();
                while (marker == 0xff) marker = input.readUnsignedByte();
                if (marker == 0xda || marker == 0xd9) break;
                long segment = input.getFilePointer() - 2;
                int length = input.readUnsignedShort();
                long next = input.getFilePointer() + length - 2;
                if (length < 2 || next > input.length()) {
                    throw new IOException("Invalid JPEG segment");
                }
                if (marker == 0xe1 && length >= XMP.length + 2) {
                    byte[] header = new byte[XMP.length];
                    input.readFully(header);
                    if (Arrays.equals(header, XMP)) {
                        byte[] xml = new byte[length - 2 - XMP.length];
                        input.readFully(xml);
                        existing = new String(xml, StandardCharsets.UTF_8);
                        start = segment;
                        end = next;
                        break;
                    }
                }
                input.seek(next);
            }
            byte[] xml = merge(existing, report).getBytes(StandardCharsets.UTF_8);
            int size = 2 + XMP.length + xml.length;
            if (size > 65535) {
                throw new IOException("Insufficient XMP space for conditions report");
            }
            try (DataOutputStream output = new DataOutputStream(new FileOutputStream(destination))) {
                input.seek(0);
                copyBytes(input, output, start);
                output.writeByte(0xff);
                output.writeByte(0xe1);
                output.writeShort(size);
                output.write(XMP);
                output.write(xml);
                input.seek(end);
                copyBytes(input, output, input.length() - end);
            }
        }
    }

    // Merge the report into a standard XMP packet while retaining existing properties.
    static String merge(String existing, String report) throws IOException {
        String original = existing == null
                ? "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"" + RDF + "\"/></x:xmpmeta>"
                : existing;
        StringWriter writer = new StringWriter();
        XmlSerializer output = Xml.newSerializer();
        output.setOutput(writer);
        boolean added = false;
        try {
            XmlPullParser input = Xml.newPullParser();
            input.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            input.setInput(new StringReader(original));
            int skippedDepth = -1;
            for (int event = input.getEventType(); event != XmlPullParser.END_DOCUMENT; event = input.nextToken()) {
                if (event == XmlPullParser.DOCDECL) {
                    throw new IOException("XMP document declarations are unsupported");
                }
                if (skippedDepth >= 0) {
                    if (event == XmlPullParser.END_TAG && input.getDepth() == skippedDepth) skippedDepth = -1;
                    continue;
                }
                if (event == XmlPullParser.START_TAG) {
                    if (CONDITIONS.equals(input.getNamespace()) && PROPERTY.equals(input.getName())) {
                        skippedDepth = input.getDepth();
                        continue;
                    }
                    for (int i = input.getNamespaceCount(input.getDepth() - 1);
                         i < input.getNamespaceCount(input.getDepth()); i++) {
                        String prefix = input.getNamespacePrefix(i);
                        output.setPrefix(prefix == null ? "" : prefix, input.getNamespaceUri(i));
                    }
                    output.startTag(input.getNamespace(), input.getName());
                    for (int i = 0; i < input.getAttributeCount(); i++) {
                        if (CONDITIONS.equals(input.getAttributeNamespace(i))
                                && PROPERTY.equals(input.getAttributeName(i))) continue;
                        output.attribute(input.getAttributeNamespace(i), input.getAttributeName(i), input.getAttributeValue(i));
                    }
                } else if (event == XmlPullParser.END_TAG) {
                    if (RDF.equals(input.getNamespace()) && "RDF".equals(input.getName()) && !added) {
                        output.setPrefix("fivedlink", CONDITIONS);
                        output.startTag(RDF, "Description");
                        output.attribute(RDF, "about", "");
                        output.startTag(CONDITIONS, PROPERTY);
                        output.text(report);
                        output.endTag(CONDITIONS, PROPERTY);
                        output.endTag(RDF, "Description");
                        added = true;
                    }
                    output.endTag(input.getNamespace(), input.getName());
                } else if (event == XmlPullParser.TEXT || event == XmlPullParser.CDSECT
                        || event == XmlPullParser.IGNORABLE_WHITESPACE) {
                    output.text(input.getText());
                } else if (event == XmlPullParser.ENTITY_REF) {
                    if (input.getText() == null) throw new IOException("Unresolved XMP entity");
                    output.text(input.getText());
                } else if (event == XmlPullParser.PROCESSING_INSTRUCTION) {
                    output.processingInstruction(input.getText());
                } else if (event == XmlPullParser.COMMENT) {
                    output.comment(input.getText());
                }
            }
            output.flush();
        } catch (XmlPullParserException | IllegalArgumentException failure) {
            throw new IOException("Could not merge conditions into XMP", failure);
        }
        if (!added) throw new IOException("Missing XMP RDF directory");
        return writer.toString();
    }

    private static void copyBytes(RandomAccessFile input, DataOutputStream output, long remaining) throws IOException {
        byte[] bytes = new byte[16384];
        while (remaining > 0) {
            int count = (int)Math.min(bytes.length, remaining);
            input.readFully(bytes, 0, count);
            output.write(bytes, 0, count);
            remaining -= count;
        }
    }
}
