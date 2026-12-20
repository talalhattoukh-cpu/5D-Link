package com.fivedlink.app;

import android.hardware.usb.UsbDeviceConnection;

import java.io.File;
import java.io.IOException;
import java.util.function.Consumer;

/** All calls, including close, run on the camera worker. */
final class CameraSession implements AutoCloseable {
    private static final String LOAD_ERROR = loadLibrary();

    private final Consumer<String> log;
    private final UsbDeviceConnection connection;
    private long handle;

    CameraSession(UsbDeviceConnection connection, int productId, String nativeDir, String filesDir,
                  Consumer<String> log) throws IOException {
        this.connection = connection;
        this.log = log;
        if (LOAD_ERROR != null) {
            connection.close();
            throw new IOException("Native libraries unavailable: " + LOAD_ERROR);
        }
        try {
            int fd = connection.getFileDescriptor();
            if (fd < 0) {
                throw new IOException("Android returned an invalid USB file descriptor");
            }
            handle = openNative(fd, productId, nativeDir, filesDir);
            if (handle == 0) {
                throw new IOException("Camera session did not initialize");
            }
        } catch (IOException | RuntimeException | Error failure) {
            connection.close();
            throw failure;
        }
    }

    private static String loadLibrary() {
        try {
            System.loadLibrary("fivedlink");
            return null;
        } catch (LinkageError e) {
            return e.getMessage();
        }
    }

    long[] telemetry(boolean legacyCanon) {
        return telemetryNative(handle, legacyCanon);
    }

    String[] scan() throws IOException {
        return scanNative(handle, false);
    }

    String[] scanCaptures() throws IOException {
        return scanNative(handle, true);
    }

    /** An image path, an empty string for an unresolved capture, or null when idle. */
    String waitForPhotoEvent(int timeoutMs) throws IOException {
        return waitNative(handle, timeoutMs);
    }

    /** One still written to the camera card, with an empty path if the driver cannot name it. */
    String captureToCard() throws IOException {
        return captureToCardNative(handle);
    }

    void download(String cameraPath, File destination) throws IOException {
        downloadNative(handle, cameraPath, destination.getAbsolutePath(), false);
    }

    void downloadJpegThumbnail(String cameraPath, File destination) throws IOException {
        downloadNative(handle, cameraPath, destination.getAbsolutePath(), true);
    }

    void deleteCameraFile(String cameraPath) throws IOException {
        deleteCameraFileNative(handle, cameraPath);
    }

    @Override
    public void close() {
        try {
            if (handle != 0) {
                closeNative(handle);
                handle = 0;
            }
        } finally {
            connection.close();
        }
    }

    @SuppressWarnings("unused") // Called by camera_bridge.c.
    private void onNativeLog(String message) {
        log.accept(message);
    }

    private native long openNative(int fd, int productId, String nativeDir, String filesDir)
            throws IOException;
    private native long[] telemetryNative(long handle, boolean legacyCanon);
    private native String[] scanNative(long handle, boolean includeRaw) throws IOException;
    private native String waitNative(long handle, int timeoutMs) throws IOException;
    private native String captureToCardNative(long handle) throws IOException;
    private native void downloadNative(long handle, String path, String destination, boolean embeddedPreview)
            throws IOException;
    private native void deleteCameraFileNative(long handle, String path) throws IOException;
    private native void closeNative(long handle);
}
