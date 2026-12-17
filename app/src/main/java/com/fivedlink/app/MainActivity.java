package com.fivedlink.app;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Typeface;
import android.hardware.usb.UsbConfiguration;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.method.ScrollingMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity {
    private static final String USB_PERMISSION = "com.fivedlink.app.USB_PERMISSION";
    private static final int CANON_VID = 0x04a9;
    private static final int PC_CONNECT_PID = 0x3101;
    private static final int PTP_PID = 0x3102;
    private static final int EVENT_WAIT_MS = 350;
    private static final int CAPTURE_SETTLE_MS = 500;
    private static final long MAX_JPEG_BYTES = 32L * 1024 * 1024;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timestamp = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private final StringBuilder diagnostics = new StringBuilder();

    private UsbManager usb;
    private UsbDevice selectedDevice;
    private PendingIntent permissionRequest;
    private volatile int generation;
    private final AtomicBoolean reviewRequested = new AtomicBoolean();
    private volatile boolean destroyed;

    private FrameLayout root;
    private LinearLayout dashboard;
    private FrameLayout fullscreen;
    private TextView status;
    private TextView logView;
    private ZoomImageView preview;
    private TextView monitorStatus;
    private Button monitorControls;
    private Button monitorButton;
    private Button reviewButton;
    private Button connectButton;
    private Button disconnectButton;

    private final BroadcastReceiver permissionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            UsbDevice device = usbDevice(intent);
            if (permissionRequest == null || intent.getIntExtra("generation", -1) != generation
                    || device == null || !device.equals(selectedDevice)) {
                return;
            }
            clearPermissionRequest();
            if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    && usb.hasPermission(device)) {
                startSession(device);
            } else {
                finishSession("USB permission denied");
            }
        }
    };

    private final BroadcastReceiver detachReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            UsbDevice device = usbDevice(intent);
            if (device != null && device.equals(selectedDevice)) {
                finishSession("Camera unplugged");
            }
        }
    };

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        usb = getSystemService(UsbManager.class);
        buildDashboard();
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(permissionReceiver, new IntentFilter(USB_PERMISSION), RECEIVER_NOT_EXPORTED);
            registerReceiver(detachReceiver, new IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED),
                    RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(permissionReceiver, new IntentFilter(USB_PERMISSION));
            registerReceiver(detachReceiver, new IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED));
        }
        log("Android " + Build.VERSION.RELEASE + " · " + String.join(", ", Build.SUPPORTED_ABIS));
        log("Supported EOS 5D modes: 04A9:3101 PC Connect · 04A9:3102 Print/PTP");
    }

    private void buildDashboard() {
        root = new FrameLayout(this);
        root.setBackgroundColor(0xff121619);
        dashboard = new LinearLayout(this);
        dashboard.setOrientation(LinearLayout.VERTICAL);
        dashboard.setPadding(dp(20), dp(10), dp(20), dp(10));
        root.addView(dashboard);

        TextView title = label("5D Link", 26, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        dashboard.addView(title);
        status = label("Connect the EOS 5D via USB OTG", 16, 0xffaee5c8);
        status.setPadding(0, dp(4), 0, dp(6));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        dashboard.addView(status);

        LinearLayout actions = new LinearLayout(this);
        connectButton = button("Connect", v -> connect());
        disconnectButton = button("Disconnect", v -> finishSession("Disconnect requested"));
        reviewButton = button("Check card", v -> {
            reviewRequested.set(true);
            log("Manual CF card check requested");
        });
        disconnectButton.setEnabled(false);
        reviewButton.setEnabled(false);
        actions.addView(connectButton, new LinearLayout.LayoutParams(0, -2, 1));
        actions.addView(disconnectButton, new LinearLayout.LayoutParams(0, -2, 1));
        actions.addView(reviewButton, new LinearLayout.LayoutParams(0, -2, 1));
        monitorButton = button("Monitor", v -> showFullscreen());
        monitorButton.setEnabled(false);
        actions.addView(monitorButton, new LinearLayout.LayoutParams(0, -2, 1));
        dashboard.addView(actions);

        TextView help = label("Start in PC Connect. Use JPEG or RAW+JPEG and wait for “Ready” before shooting.",
                14, 0xffbec6cc);
        help.setPadding(0, dp(6), 0, dp(4));
        dashboard.addView(help);

        LinearLayout diagnosticHeader = new LinearLayout(this);
        diagnosticHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView diagnosticTitle = label("Connection diagnostics", 16, Color.WHITE);
        diagnosticTitle.setTypeface(Typeface.DEFAULT_BOLD);
        diagnosticHeader.addView(diagnosticTitle, new LinearLayout.LayoutParams(0, -2, 1));
        diagnosticHeader.addView(button("Copy", v -> copyDiagnostics()));
        dashboard.addView(diagnosticHeader);

        logView = label("", 12, 0xffd1dae0);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setMovementMethod(new ScrollingMovementMethod());
        logView.setPadding(dp(10), dp(8), dp(10), dp(8));
        logView.setBackgroundColor(0xff1d252a);
        dashboard.addView(logView, new LinearLayout.LayoutParams(-1, 0, 1));

        fullscreen = new FrameLayout(this);
        fullscreen.setBackgroundColor(Color.BLACK);
        fullscreen.setVisibility(View.GONE);
        root.addView(fullscreen, new FrameLayout.LayoutParams(-1, -1));

        preview = new ZoomImageView(this);
        preview.setOnClickListener(v -> monitorControls.setVisibility(
                monitorControls.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        fullscreen.addView(preview, new FrameLayout.LayoutParams(-1, -1));

        monitorStatus = label("", 20, 0xffbec6cc);
        monitorStatus.setGravity(Gravity.CENTER);
        monitorStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        fullscreen.addView(monitorStatus, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        monitorControls = button("Controls", v -> hideFullscreen());
        monitorControls.setVisibility(View.GONE);
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        top.topMargin = dp(12);
        fullscreen.addView(monitorControls, top);
        setContentView(root);
    }

    private void connect() {
        UsbDevice candidate = null;
        for (UsbDevice device : usb.getDeviceList().values()) {
            if (device.getVendorId() != CANON_VID) {
                continue;
            }
            if (device.getProductId() == PC_CONNECT_PID || device.getProductId() == PTP_PID) {
                candidate = device;
                break;
            }
            log(String.format(Locale.US, "Other Canon USB device %04X:%04X", CANON_VID, device.getProductId()));
        }
        if (candidate == null) {
            updateStatus("No supported EOS 5D detected");
            return;
        }

        ++generation;
        selectedDevice = candidate;
        setConnecting(true);
        describeUsb(candidate);
        if (usb.hasPermission(candidate)) {
            startSession(candidate);
            return;
        }
        updateStatus("Waiting for Android USB permission");
        Intent callback = new Intent(USB_PERMISSION).setPackage(getPackageName());
        callback.putExtra("generation", generation);
        permissionRequest = PendingIntent.getBroadcast(this, generation, callback,
                PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_MUTABLE);
        try {
            usb.requestPermission(candidate, permissionRequest);
        } catch (RuntimeException e) {
            finishSession("USB permission request failed: " + e.getMessage());
        }
    }

    private void describeUsb(UsbDevice device) {
        log(String.format(Locale.US, "Detected %04X:%04X · %s · %s", device.getVendorId(),
                device.getProductId(), modeName(device), device.getDeviceName()));
        for (int c = 0; c < device.getConfigurationCount(); c++) {
            UsbConfiguration configuration = device.getConfiguration(c);
            for (int i = 0; i < configuration.getInterfaceCount(); i++) {
                UsbInterface iface = configuration.getInterface(i);
                log(String.format(Locale.US, "USB cfg %d iface %d alt %d class %02X/%02X/%02X",
                        configuration.getId(), iface.getId(), iface.getAlternateSetting(),
                        iface.getInterfaceClass(), iface.getInterfaceSubclass(), iface.getInterfaceProtocol()));
                for (int e = 0; e < iface.getEndpointCount(); e++) {
                    UsbEndpoint endpoint = iface.getEndpoint(e);
                    log(String.format(Locale.US, "  endpoint 0x%02X type %d max packet %d",
                            endpoint.getAddress(), endpoint.getType(), endpoint.getMaxPacketSize()));
                }
            }
        }
    }

    private void startSession(UsbDevice device) {
        int ticket = generation;
        updateStatus("Opening " + modeName(device) + " camera session");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        worker.execute(() -> runSession(ticket, device));
    }

    private void runSession(int ticket, UsbDevice device) {
        if (!isCurrent(ticket)) {
            return;
        }
        try {
            UsbDeviceConnection connection = usb.openDevice(device);
            if (connection == null) {
                throw new IOException("Android could not open the authorized USB device");
            }
            postLog(ticket, "Android USB permission granted and device opened");
            try (CameraSession camera = new CameraSession(connection, device.getProductId(),
                    getApplicationInfo().nativeLibraryDir, getFilesDir().getAbsolutePath(), message -> postLog(ticket, message))) {
                if (!isCurrent(ticket)) {
                    return;
                }
                if (device.getProductId() == PTP_PID) {
                    reviewPtp(ticket, camera);
                } else {
                    postStatus(ticket, "Camera responded. Reading CF card.");
                    watch(ticket, camera);
                }
            }
        } catch (IOException | RuntimeException | LinkageError e) {
            post(ticket, () -> finishSession("Connection stopped: " + e.getMessage()));
        }
    }

    private void reviewPtp(int ticket, CameraSession camera) {
        postStatus(ticket, "Print/PTP connected · checking CF card");
        try {
            int count = camera.storageCount();
            postLog(ticket, "PTP storage query succeeded · " + count + " storage volumes");
        } catch (IOException e) {
            postLog(ticket, e.getMessage());
        }
        post(ticket, () -> {
            reviewButton.setEnabled(true);
            updateStatus("Print/PTP · tap Check card to open an existing photo");
        });

        Set<String> reportedFailures = new HashSet<>();
        while (isCurrent(ticket)) {
            if (!reviewRequested.getAndSet(false)) {
                SystemClock.sleep(100);
                continue;
            }
            try {
                postLog(ticket, "Reading JPEGs from the CF card");
                String[] paths = camera.scan();
                if (isCurrent(ticket)) {
                    Arrays.sort(paths);
                    reviewLatest(ticket, camera, paths, reportedFailures);
                }
            } catch (IOException e) {
                postLog(ticket, e.getMessage());
            }
        }
    }

    private void watch(int ticket, CameraSession camera) throws IOException {
        String[] baseline = camera.scan();
        Set<String> seen = new HashSet<>(Arrays.asList(baseline));
        Set<String> reportedFailures = new HashSet<>();
        postLog(ticket, "Storage listing succeeded · " + seen.size() + " existing JPEGs");
        post(ticket, () -> {
            reviewButton.setEnabled(true);
            monitorButton.setEnabled(true);
            updateStatus("Ready · press the camera shutter");
            monitorStatus.setText("Press the camera shutter\nTap for controls");
            showFullscreen();
        });

        long checkAfterCapture = Long.MAX_VALUE;
        int eventErrors = 0;
        boolean waitForEvents = true;
        boolean hasPreviewed = false;
        while (isCurrent(ticket)) {
            if (waitForEvents) {
                try {
                    String path = camera.waitForPhotoEvent(EVENT_WAIT_MS);
                    eventErrors = 0;
                    if (path != null && isCurrent(ticket)) {
                        if (path.isEmpty()) {
                            checkAfterCapture = SystemClock.elapsedRealtime() + CAPTURE_SETTLE_MS;
                        } else if (!seen.contains(path)) {
                            if (tryPreview(ticket, camera, path, reportedFailures)) {
                                seen.add(path);
                                hasPreviewed = true;
                            } else {
                                checkAfterCapture = SystemClock.elapsedRealtime() + CAPTURE_SETTLE_MS;
                            }
                        }
                    }
                } catch (IOException e) {
                    postLog(ticket, e.getMessage());
                    if (++eventErrors >= 3) {
                        waitForEvents = false;
                        post(ticket, () -> {
                            String message = "Automatic preview paused · use Controls → Check card";
                            updateStatus(message);
                            monitorStatus.setText(message);
                            if (fullscreen.getVisibility() == View.VISIBLE) {
                                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                            }
                        });
                    } else {
                        SystemClock.sleep(EVENT_WAIT_MS);
                    }
                }
            } else if (!reviewRequested.get()) {
                SystemClock.sleep(EVENT_WAIT_MS);
            }

            if (!isCurrent(ticket)) {
                return;
            }
            boolean manual = reviewRequested.getAndSet(false);
            if (!manual && SystemClock.elapsedRealtime() < checkAfterCapture) {
                continue;
            }
            checkAfterCapture = Long.MAX_VALUE;
            try {
                String[] paths = camera.scan();
                Arrays.sort(paths);
                boolean foundNew = false;
                for (String path : paths) {
                    if (!isCurrent(ticket)) {
                        return;
                    }
                    if (!seen.contains(path) && tryPreview(ticket, camera, path, reportedFailures)) {
                        seen.add(path);
                        hasPreviewed = true;
                        foundNew = true;
                    }
                }
                if (manual && !waitForEvents && isCurrent(ticket)) {
                    eventErrors = 0;
                    waitForEvents = true;
                    post(ticket, () -> {
                        updateStatus("Ready · press the camera shutter");
                        monitorStatus.setText("Press the camera shutter\nTap for controls");
                    });
                }
                if (manual && !foundNew && isCurrent(ticket)) {
                    if (hasPreviewed) {
                        post(ticket, this::showFullscreen);
                    } else {
                        hasPreviewed = reviewLatest(ticket, camera, paths, reportedFailures);
                    }
                }
            } catch (IOException e) {
                postLog(ticket, e.getMessage());
            }
        }
    }

    private boolean reviewLatest(int ticket, CameraSession camera, String[] sortedPaths, Set<String> failures) {
        if (sortedPaths.length == 0) {
            postLog(ticket, "No JPEGs found in DCIM");
            return false;
        }
        String path = sortedPaths[sortedPaths.length - 1];
        failures.remove(path);
        return tryPreview(ticket, camera, path, failures);
    }

    private boolean tryPreview(int ticket, CameraSession camera, String path, Set<String> failures) {
        try {
            showPhoto(ticket, camera, path);
            failures.remove(path);
            return true;
        } catch (IOException e) {
            if (failures.add(path)) {
                postLog(ticket, "JPEG " + path + ": " + e.getMessage());
            }
            return false;
        }
    }

    private void showPhoto(int ticket, CameraSession camera, String path) throws IOException {
        File temporary = File.createTempFile("photo-", ".jpg", getCacheDir());
        Bitmap bitmap;
        long bytes;
        try {
            camera.download(path, temporary);
            bytes = temporary.length();
            if (bytes == 0 || bytes > MAX_JPEG_BYTES) {
                throw new IOException("Downloaded JPEG size outside preview limit");
            }
            bitmap = decodeJpeg(temporary);
            if (bitmap == null) {
                throw new IOException("Android could not decode the JPEG");
            }
        } finally {
            if (!temporary.delete()) {
                postLog(ticket, "Could not remove temporary preview");
            }
        }

        if (!isCurrent(ticket)) {
            return;
        }
        String filename = path.substring(path.lastIndexOf('/') + 1);
        post(ticket, () -> {
            preview.setPhoto(bitmap);
            monitorButton.setEnabled(true);
            log(String.format(Locale.US, "Preview %s · %,d bytes · %d × %d", filename, bytes,
                    bitmap.getWidth(), bitmap.getHeight()));
            showFullscreen();
        });
    }

    private Bitmap decodeJpeg(File jpeg) throws IOException {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(jpeg), (decoder, info, source) -> {
                int width = info.getSize().getWidth();
                int height = info.getSize().getHeight();
                if ((long) width * height > 20_000_000L) {
                    decoder.setTargetSampleSize(2);
                }
            });
        }
        return BitmapFactory.decodeFile(jpeg.getAbsolutePath());
    }

    private void finishSession(String message) {
        ++generation;
        reviewRequested.set(false);
        selectedDevice = null;
        clearPermissionRequest();
        setConnecting(false);
        reviewButton.setEnabled(false);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        boolean hasPhoto = preview.getDrawable() != null;
        monitorButton.setEnabled(hasPhoto);
        updateStatus(message);
        if (fullscreen.getVisibility() == View.VISIBLE) {
            if (hasPhoto) {
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            } else {
                hideFullscreen();
            }
        }
    }

    private void clearPermissionRequest() {
        if (permissionRequest != null) {
            permissionRequest.cancel();
            permissionRequest = null;
        }
    }

    private void setConnecting(boolean connecting) {
        connectButton.setEnabled(!connecting);
        disconnectButton.setEnabled(connecting);
    }

    private boolean isCurrent(int ticket) {
        return !destroyed && generation == ticket;
    }

    private void post(int ticket, Runnable action) {
        main.post(() -> {
            if (isCurrent(ticket)) {
                action.run();
            }
        });
    }

    private void postLog(int ticket, String message) {
        post(ticket, () -> log(message));
    }

    private void postStatus(int ticket, String message) {
        post(ticket, () -> updateStatus(message));
    }

    private void updateStatus(String message) {
        status.setText(message);
        log(message);
    }

    private void log(String message) {
        String line = timestamp.format(new Date()) + "  " + message + "\n";
        android.util.Log.i("5DLink", message);
        diagnostics.append(line);
        if (diagnostics.length() > 36_000) {
            int cutoff = diagnostics.indexOf("\n", diagnostics.length() - 30_000);
            if (cutoff >= 0) {
                diagnostics.delete(0, cutoff + 1);
            }
        }
        logView.setText(diagnostics.toString());
    }

    private void copyDiagnostics() {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        clipboard.setPrimaryClip(ClipData.newPlainText("5D Link diagnostics", diagnostics.toString()));
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(this, "Diagnostics copied", Toast.LENGTH_SHORT).show();
        }
    }

    private void showFullscreen() {
        dashboard.setVisibility(View.GONE);
        monitorStatus.setVisibility(preview.getDrawable() == null ? View.VISIBLE : View.GONE);
        monitorControls.setVisibility(View.GONE);
        fullscreen.setVisibility(View.VISIBLE);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else {
            root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    private void hideFullscreen() {
        fullscreen.setVisibility(View.GONE);
        dashboard.setVisibility(View.VISIBLE);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.show(WindowInsets.Type.systemBars());
            }
        } else {
            root.setSystemUiVisibility(0);
        }
    }

    @Override
    public void onBackPressed() {
        if (fullscreen.getVisibility() == View.VISIBLE) {
            hideFullscreen();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        ++generation;
        clearPermissionRequest();
        unregisterReceiver(permissionReceiver);
        unregisterReceiver(detachReceiver);
        worker.shutdown();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    private UsbDevice usbDevice(Intent intent) {
        return Build.VERSION.SDK_INT >= 33
                ? intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice.class)
                : intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
    }

    private static String modeName(UsbDevice device) {
        return device.getProductId() == PC_CONNECT_PID ? "PC Connect" : "Print/PTP";
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private Button button(String text, View.OnClickListener action) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(text);
        view.setOnClickListener(action);
        return view;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
