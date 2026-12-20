package com.fivedlink.app;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class PhotoDetails {
    static final String SEPARATOR = "   ";

    private final Map<String, String> summary = new HashMap<>();
    private final Map<String, String> exif = new HashMap<>();
    private final Map<String, String> canon = new HashMap<>();
    private final List<PhotoMetadata.Section> sections = new ArrayList<>();

    private PhotoDetails(PhotoMetadata metadata) {
        index(metadata.details, summary);
        for (PhotoMetadata.Section section : metadata.sections) {
            switch (section.title) {
                case "Exif IFD0":
                case "Exif SubIFD":
                case "Exif Image":
                    index(section.entries, exif);
                    break;
                case "Canon MakerNotes":
                    index(section.entries, canon);
                    break;
                default:
                    break;
            }
        }
    }

    static List<PhotoMetadata.Section> organize(PhotoMetadata metadata) {
        PhotoDetails details = new PhotoDetails(metadata);
        details.buildSections();
        return details.sections;
    }

    private void buildSections() {
        List<String> attribution = new ArrayList<>();
        for (String field : new String[]{"Photographer", "Copyright", "Contact email", "Contact phone", "Contact website"}) {
            add(attribution, field, summary.get(field));
        }
        addSection("Embedded photographer information", attribution);
        List<String> exposure = new ArrayList<>();
        add(exposure, "Shooting mode", summary.get("Shooting mode"));
        add(exposure, "Shutter speed", summary.get("Shutter speed"));
        add(exposure, "Aperture", summary.get("Aperture"));
        add(exposure, "ISO", summary.get("ISO"));
        add(exposure, "Exposure compensation", summary.get("Exposure compensation"));
        add(exposure, "Metering", first(exif.get("Metering Mode"), canon.get("Metering Mode")));
        add(exposure, "Flash", first(exif.get("Flash"), canon.get("Flash Activity")));
        addSection("Exposure and lighting", exposure);

        List<String> focus = new ArrayList<>();
        add(focus, "Focus mode", canon.get("Focus Mode"));
        add(focus, "Drive mode", canon.get("Continuous Drive Mode"));
        add(focus, "Self-timer", canon.get("Self Timer Delay"));
        addSection("Focus and drive", focus);

        List<String> camera = new ArrayList<>();
        add(camera, "Camera", summary.get("Camera"));
        add(camera, "Lens", first(summary.get("Lens"), canon.get("Lens Type")));
        add(camera, "Focal length", summary.get("Focal length"));
        String firmware = canon.get("Firmware Version");
        if (firmware != null && firmware.startsWith("Firmware Version ")) {
            firmware = firmware.substring("Firmware Version ".length());
        }
        add(camera, "Firmware", firmware);
        addSection("Camera and lens", camera);

        List<String> image = new ArrayList<>();
        add(image, "Captured", summary.get("Captured"));
        add(image, "White balance", exif.get("White Balance Mode"));
        add(image, "Color space", exif.get("Color Space"));
        add(image, "Quality", canon.get("Quality"));
        add(image, "Image size setting", canon.get("Image Size"));
        add(image, "Orientation", exif.get("Orientation"));
        addSection("Image and color", image);
    }

    private void addSection(String title, List<String> rows) {
        if (!rows.isEmpty()) {
            sections.add(new PhotoMetadata.Section(title, rows));
        }
    }

    private static void index(List<String> rows, Map<String, String> fields) {
        for (String row : rows) {
            int split = row.indexOf(SEPARATOR);
            if (split < 0) {
                continue;
            }
            String name = row.substring(0, split);
            String value = row.substring(split + SEPARATOR.length()).trim();
            if (isReadable(value)) {
                fields.putIfAbsent(name, value);
            }
        }
    }

    private static boolean isReadable(String value) {
        return !value.isEmpty() && !"65535".equals(value)
                && !value.toLowerCase(Locale.ROOT).startsWith("unknown") && value.indexOf('\ufffd') < 0;
    }

    private static void add(List<String> rows, String name, String value) {
        if (value != null && !value.isEmpty()) {
            rows.add(name + SEPARATOR + value);
        }
    }

    private static String first(String primary, String fallback) {
        return primary != null ? primary : fallback;
    }
}
