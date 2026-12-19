package com.fivedlink.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.MediaStore;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;

final class PhotoStorage {
    static final String RAW_MIME_TYPE = "image/x-canon-cr2";
    private PhotoStorage() {
    }

    static void saveToGallery(ContentResolver resolver, File source, String filename) throws IOException {
        saveMedia(resolver, source, filename, "image/jpeg", Environment.DIRECTORY_PICTURES,
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY));
    }

    static void saveRawToDownloads(ContentResolver resolver, File source, String filename) throws IOException {
        saveMedia(resolver, source, filename, RAW_MIME_TYPE, Environment.DIRECTORY_DOWNLOADS,
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY));
    }

    private static void saveMedia(ContentResolver resolver, File source, String filename, String mimeType,
                                  String directory, Uri collection) throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, filename);
        values.put(MediaStore.Images.Media.MIME_TYPE, mimeType);
        values.put(MediaStore.Images.Media.RELATIVE_PATH, directory + "/5D Link");
        values.put(MediaStore.Images.Media.IS_PENDING, 1);

        Uri destination = resolver.insert(collection, values);
        if (destination == null) {
            throw new IOException("Could not create a phone storage entry");
        }
        try {
            copy(resolver, source, destination);
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.Images.Media.IS_PENDING, 0);
            if (resolver.update(destination, ready, null, null) != 1) {
                throw new IOException("Could not publish the phone storage entry");
            }
        } catch (IOException | RuntimeException e) {
            try {
                resolver.delete(destination, null, null);
            } catch (RuntimeException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            throw e;
        }
    }

    static void saveJpegToFolder(ContentResolver resolver, File source, String filename, Uri tree)
            throws IOException {
        Uri folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        Uri destination = DocumentsContract.createDocument(resolver, folder, "image/jpeg", filename);
        if (destination == null) {
            throw new IOException("Could not create a file in the selected folder");
        }
        saveToDocument(resolver, source, destination);
    }

    static void saveToDocument(ContentResolver resolver, File source, Uri destination) throws IOException {
        try {
            copy(resolver, source, destination);
        } catch (IOException | RuntimeException e) {
            try {
                DocumentsContract.deleteDocument(resolver, destination);
            } catch (IOException | RuntimeException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            throw e;
        }
    }

    private static void copy(ContentResolver resolver, File source, Uri destination) throws IOException {
        try (OutputStream output = resolver.openOutputStream(destination, "w")) {
            if (output == null) {
                throw new IOException("Could not open the destination");
            }
            Files.copy(source.toPath(), output);
        }
    }
}
