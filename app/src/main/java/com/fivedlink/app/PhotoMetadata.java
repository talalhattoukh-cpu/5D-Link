package com.fivedlink.app;

import androidx.exifinterface.media.ExifInterface;

import com.drew.imaging.jpeg.JpegMetadataReader;
import com.drew.imaging.jpeg.JpegProcessingException;
import com.drew.imaging.tiff.TiffMetadataReader;
import com.drew.imaging.tiff.TiffProcessingException;
import com.drew.metadata.Directory;
import com.drew.metadata.Metadata;
import com.drew.metadata.Tag;
import com.drew.metadata.xmp.XmpDirectory;
import com.drew.imaging.jpeg.JpegSegmentMetadataReader;
import com.drew.metadata.xmp.XmpReader;
import com.adobe.internal.xmp.XMPException;
import com.adobe.internal.xmp.XMPMeta;
import com.adobe.internal.xmp.properties.XMPProperty;
import java.util.Arrays;
import com.drew.metadata.exif.ExifDirectoryBase;
import com.drew.metadata.exif.ExifReader;
import com.drew.metadata.exif.GpsDirectory;
import com.drew.metadata.exif.makernotes.CanonMakernoteDirectory;

import java.io.File;
import java.io.IOException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

final class PhotoMetadata {
    static final PhotoMetadata EMPTY = new PhotoMetadata(Collections.emptyList(), Collections.emptyList(),
            Collections.emptyList(), null, 0, false);

    final List<String> exposure;
    final List<String> details;
    final List<Section> sections;
    final String shootingMode;
    final int rotation;
    final boolean flipped;

    static final class Section {
        final String title;
        final List<String> entries;

        Section(String title, List<String> entries) {
            this.title = title;
            this.entries = entries;
        }
    }

    private PhotoMetadata(List<String> exposure, List<String> details, List<Section> sections,
                          String shootingMode, int rotation, boolean flipped) {
        this.exposure = exposure;
        this.details = details;
        this.sections = sections;
        this.shootingMode = shootingMode;
        this.rotation = rotation;
        this.flipped = flipped;
    }

    static PhotoMetadata read(File original) throws IOException {
        ExifInterface exif = new ExifInterface(original);
        Metadata metadata = readDetailedMetadata(original);
        CanonMakernoteDirectory canon = metadata.getFirstDirectoryOfType(CanonMakernoteDirectory.class);
        String mode = shootingMode(
                tag(canon, CanonMakernoteDirectory.CameraSettings.TAG_EXPOSURE_MODE),
                tag(canon, CanonMakernoteDirectory.CameraSettings.TAG_EASY_SHOOTING_MODE),
                tag(canon, CanonMakernoteDirectory.ShotInfo.TAG_BULB_DURATION),
                exif.getAttributeInt(ExifInterface.TAG_EXPOSURE_PROGRAM, -1));
        List<String> exposure = new ArrayList<>();
        List<String> details = new ArrayList<>();

        double seconds = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, Double.NaN);
        if (positive(seconds)) {
            String shutter = seconds < 0.3
                    ? "1/" + number(1 / seconds, "0.#") + " s"
                    : number(seconds, "0.###") + " s";
            exposure.add(shutter);
            details.add("Shutter speed   " + shutter);
        }
        addNumber(exposure, details, "Aperture", "ƒ/", "",
                exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, Double.NaN));
        int iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0);
        if (iso > 0 && iso < 65535) {
            exposure.add("ISO " + iso);
            details.add("ISO   " + iso);
        }
        addNumber(exposure, details, "Focal length", "", " mm",
                exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, Double.NaN));
        addText(details, "Shooting mode", mode);

        if (exif.getDateTimeOriginal() != null) {
            String captured = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
            String subsecond = exif.getAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL);
            String offset = exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL);
            if (captured != null && subsecond != null && subsecond.matches("[0-9]{1,9}")) {
                captured += "." + subsecond;
            }
            if (captured != null && offset != null && offset.matches("[+-][0-9]{2}:[0-9]{2}")) {
                captured += " " + offset;
            }
            addText(details, "Captured", captured);
        }
        addText(details, "Camera", exif.getAttribute(ExifInterface.TAG_MODEL));
        String lens = exif.getAttribute(ExifInterface.TAG_LENS_MODEL);
        if ((lens == null || lens.trim().isEmpty()) && canon != null) {
            String canonLens = canon.getDescription(CanonMakernoteDirectory.CameraSettings.TAG_LENS_TYPE);
            if (canonLens != null && !canonLens.toLowerCase(Locale.ROOT).startsWith("unknown")) {
                lens = canonLens;
            }
        }
        addText(details, "Lens", lens);
        double bias = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, Double.NaN);
        if (Double.isFinite(bias)) {
            details.add("Exposure compensation   " + number(bias, "+0.##;-0.##") + " EV");
        }
        readAttribution(details, exif, metadata);
        return new PhotoMetadata(exposure, details, readSections(metadata), mode,
                exif.getRotationDegrees(), exif.isFlipped());
    }

    private static Metadata readDetailedMetadata(File original) {
        try {
            // CR2 stores its EXIF and MakerNotes in TIFF directories outside the preview JPEG.
            if (original.getName().toLowerCase(Locale.ROOT).endsWith(".cr2")) {
                return TiffMetadataReader.readMetadata(original);
            }
            return JpegMetadataReader.readMetadata(original, Arrays.<JpegSegmentMetadataReader>asList(new ExifReader(), new XmpReader()));
        } catch (IOException | JpegProcessingException | TiffProcessingException | RuntimeException ignored) {
            return new Metadata();
        }
    }

    private static void readAttribution(List<String> details, ExifInterface exif, Metadata metadata) {
        String[] values = {exif.getAttribute(ExifInterface.TAG_ARTIST),
                exif.getAttribute(ExifInterface.TAG_COPYRIGHT), null, null, null};
        XmpDirectory directory = metadata.getFirstDirectoryOfType(XmpDirectory.class);
        if (directory != null && directory.getXMPMeta() != null) {
            XMPMeta xmp = directory.getXMPMeta();
            String dc = "http://purl.org/dc/elements/1.1/";
            String iptc = PhotographerProfile.IPTC;
            for (int i = 0; i < values.length; i++) {
                try {
                    XMPProperty property = i == 0 ? xmp.getArrayItem(dc, "creator", 1)
                            : i == 1 ? xmp.getLocalizedText(dc, "rights", null, "x-default")
                            : xmp.getStructField(iptc, "CreatorContactInfo", iptc,
                                    new String[]{"CiEmailWork", "CiTelWork", "CiUrlWork"}[i - 2]);
                    if (property != null && property.getValue() != null && !property.getValue().trim().isEmpty()) {
                        values[i] = property.getValue();
                    }
                } catch (XMPException | RuntimeException ignored) {
                    // A malformed optional property must not hide EXIF or other readable fields.
                }
            }
        }
        String[] labels = {"Photographer", "Copyright", "Contact email", "Contact phone", "Contact website"};
        for (int i = 0; i < values.length; i++) addText(details, labels[i], values[i]);
    }

    private static int tag(Directory directory, int tag) {
        Integer value = directory == null ? null : directory.getInteger(tag);
        return value == null ? -1 : value;
    }

    static String shootingMode(int canonExposure, int canonEasy, int bulbDuration, int exposureProgram) {
        switch (canonExposure) {
            case 0:
                if (canonEasy == 0) {
                    return "Auto · Full auto";
                }
                break;
            case 1: return "P · Program AE";
            case 2: return "Tv · Shutter priority";
            case 3: return "Av · Aperture priority";
            case 4: return bulbDuration > 0 && bulbDuration < 65535 ? "B · Bulb" : "M · Manual";
            case 5: return "Depth-of-field AE";
            case 7: return "B · Bulb";
            default: break;
        }
        switch (exposureProgram) {
            case 1: return "M · Manual";
            case 2: return "P · Program AE";
            case 3: return "Av · Aperture priority";
            case 4: return "Tv · Shutter priority";
            default: return null;
        }
    }

    private static List<Section> readSections(Metadata metadata) {
        List<Section> sections = new ArrayList<>();
        try {
            for (Directory directory : metadata.getDirectories()) {
                if (!(directory instanceof ExifDirectoryBase) && !(directory instanceof GpsDirectory)
                        && !(directory instanceof CanonMakernoteDirectory)) {
                    continue;
                }
                List<String> entries = new ArrayList<>();
                for (Tag tag : directory.getTags()) {
                    if (!tag.hasTagName() || tag.getTagType() == ExifDirectoryBase.TAG_MAKERNOTE
                            || "Padding".equals(tag.getTagName())) {
                        continue;
                    }
                    String value = tag.getDescription();
                    if (value != null && (value.indexOf('\ufffd') >= 0
                            || value.chars().anyMatch(character -> Character.isISOControl(character)
                            && character != '\n' && character != '\r' && character != '\t'))) {
                        continue;
                    }
                    if (value != null && value.length() > 1024) {
                        value = value.substring(0, 1024) + "…";
                    }
                    addText(entries, tag.getTagName(), value);
                }
                if (!entries.isEmpty()) {
                    String name = directory instanceof CanonMakernoteDirectory
                            ? "Canon MakerNotes" : directory.getName();
                    sections.add(new Section(name, entries));
                }
            }
        } catch (RuntimeException ignored) {
            // Detailed tags are optional. Keep the standard exposure information if decoding fails.
        }
        return sections;
    }

    private static void addNumber(List<String> exposure, List<String> details, String label,
                                  String prefix, String suffix, double value) {
        if (positive(value)) {
            String display = prefix + number(value, "0.#") + suffix;
            exposure.add(display);
            details.add(label + "   " + display);
        }
    }

    private static boolean positive(double value) {
        return Double.isFinite(value) && value > 0;
    }

    private static void addText(List<String> details, String label, String value) {
        if (value != null && !value.trim().isEmpty() && !"unknown".equalsIgnoreCase(value.trim())) {
            details.add(label + "   " + value.trim());
        }
    }

    private static String number(double value, String pattern) {
        return new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.getDefault())).format(value);
    }
}
