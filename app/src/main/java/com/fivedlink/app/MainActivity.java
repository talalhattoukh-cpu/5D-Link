package com.fivedlink.app;

import static com.fivedlink.app.UiStyle.*;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ColorSpace;
import android.graphics.ImageDecoder;
import android.graphics.Insets;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.ProgressBar;
import android.hardware.usb.UsbConfiguration;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.location.Location;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.util.LruCache;
import android.text.method.ScrollingMovementMethod;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

public final class MainActivity extends Activity {
    private static final String USB_PERMISSION = "com.fivedlink.app.USB_PERMISSION";
    private static final int CANON_VID = 0x04a9;
    private static final int PC_CONNECT_PID = 0x3101;
    private static final int PTP_PID = 0x3102;
    private static final int EVENT_WAIT_MS = 350;
    private static final int CREATE_PHOTO_DOCUMENT = 1;
    private static final int LOCATION_PERMISSION = 2;
    private static final int COPY_PHOTO_FOLDER = 3;
    private static final int CONDITIONS_LOCATION_PERMISSION = 4;
    private static final String CONDITIONS_REPORT = "conditions_report";
    private static final String GPS_GEOTAGGING = "gps_geotagging";
    private static final int REVIEW_GAP_DP = SPACE;
    private static final float DISCONNECTED_BACKDROP_SHADE = 0.44f;
    private static final int RECENT_PHOTO_LIMIT = 5;
    private static final long MAX_PREVIEW_PIXELS = 20_000_000L;
    private static final long MAX_JPEG_BYTES = 32L * 1024 * 1024;
    private static final String ORIENTATION = "orientation";
    private static final String[] ORIENTATION_LABELS = {"Follow phone", "Portrait", "Landscape"};
    private static final int[] ORIENTATIONS = {ActivityInfo.SCREEN_ORIENTATION_FULL_USER,
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE};
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService photoStorage = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timestamp = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private final StringBuilder diagnostics = new StringBuilder();

    private UsbManager usb;
    private UsbDevice selectedDevice;
    private final Set<String> attemptedUsbDevices = new HashSet<>();
    private PendingIntent permissionRequest;
    private volatile int generation;
    private final AtomicReference<ReviewAction> reviewRequested = new AtomicReference<>();
    private final AtomicReference<GalleryRequest> galleryRequest = new AtomicReference<>();
    private final AtomicReference<BatchCopy> batchCopy = new AtomicReference<>();
    private List<String> pendingCopyPaths = Collections.emptyList();
    private int pendingCopyGeneration;
    private final AtomicReference<List<String>> thumbnailRequests = new AtomicReference<>(Collections.emptyList());
    private final AtomicReference<String> thumbnailInFlight = new AtomicReference<>();
    private final LruCache<String, Bitmap> cardThumbnails = new LruCache<>(72);
    private final Set<String> failedThumbnails = new HashSet<>();
    private boolean cameraThumbnailUnsupported;
    private boolean cardOpenRequested;
    private boolean filteredReview;
    private volatile boolean gridOpen;
    private String cardReviewPath;
    private volatile boolean destroyed;
    private final List<PreviewPhoto> recentPhotos = new ArrayList<>();
    private PreviewPhoto displayedPhoto;
    private PreviewPhoto latestCapture;
    private PreviewPhoto loadingPhoto;
    private boolean loadingPhotoSuperseded;
    private PreviewPhoto savingPhoto;
    private SaveFormat savingFormat;
    private boolean waitingForRaw;
    private final AtomicReference<RawSaveRequest> rawSaveRequest = new AtomicReference<>();
    private final Map<String, String> rawPathsByStem = new HashMap<>();
    private boolean choosingDestination;
    private int orientationChoice;
    private CaptureLocation captureLocation;
    private boolean geotaggingEnabled;
    private volatile boolean conditionsEnabled;
    private CaptureWeather captureWeather;
    private LinearLayout bottomNavigation;
    private final List<Button> navigationButtons = new ArrayList<>();
    private ScrollView settingsPage;
    private QuickReferenceView guidePage;
    private String selectedTab = "Capture";
    private volatile boolean languageRestartPending;
    private final java.util.concurrent.atomic.AtomicInteger cameraWorkers = new java.util.concurrent.atomic.AtomicInteger();
    private boolean languageRecreating;
    private ConnectionPulse dashboardPulse;
    private ConnectionPulse viewerPulse;
    private final Runnable languageRestartCheck = this::maybeRestartForLanguage;
    private final java.util.concurrent.atomic.AtomicReference<BatchDelete> batchDelete = new java.util.concurrent.atomic.AtomicReference<>();
    private Button languageButton;
    private Button conditionsButton;
    private Button photographerButton;
    private volatile PhotographerProfile photographerProfile;
    private boolean foreground;
    private boolean captureSession;
    private boolean remoteShutterInProgress;
    private Button remoteShutterButton;
    private Button geotaggingButton;

    private FrameLayout root;
    private ScrollView dashboard;
    private FrameLayout dashboardHero;
    private ImageView dashboardBackdrop;
    private View dashboardBackdropShade;
    private boolean backdropConnected;
    private ProgressBar refreshProgress;
    private LinearLayout dashboardColumns;
    private LinearLayout connectionColumn;
    private LinearLayout reviewColumn;
    private LinearLayout photoCard;
    private CameraGalleryView cameraGallery;
    private final Map<String, PreviewPhoto> recentEntries = new LinkedHashMap<>();
    private LinearLayout photoExposure;
    private LinearLayout monitorExposure;
    private ImageView dashboardPhoto;
    private TextView photoTitle;
    private TextView photoShootingMode;
    private TextView emptyPhoto;
    private LinearLayout diagnosticsCard;
    private View diagnosticsBody;
    private Button diagnosticsButton;
    private FrameLayout fullscreen;
    private TextView status;
    private TextView logView;
    private ZoomImageView preview;
    private TextView monitorStatus;
    private TextView connectionIndicator;
    private TextView dashboardConnection;
    private TextView cameraCardSpace;
    private TextView cameraBattery;
    private LinearLayout monitorControls;
    private boolean monitorControlsVisible;
    private LinearLayout historyControls;
    private TextView photoPosition;
    private Button olderButton;
    private Button newerButton;
    private Button zoomButton;
    private Button saveButton;
    private Button saveRawButton;
    private Button monitorButton;
    private Button reviewButton;
    private Button connectButton;
    private Button disconnectButton;
    private Button infoButton;
    private Button dashboardInfoButton;
    private Button monitorBackButton;
    private Button monitorGalleryButton;
    private Button deleteButton;

    private enum GalleryAction { LIST, OPEN, DELETE }
    private enum SaveFormat { JPEG, RAW }

    private static final class CaptureInfo {
        final Location location;
        final PhotoConditions conditions;

        CaptureInfo(Location location, PhotoConditions conditions) {
            this.location = location;
            this.conditions = conditions;
        }
    }

    private static final class RemoteReconnect extends IOException {
        final Set<String> previousFiles;
        final CaptureInfo captureLocation;

        RemoteReconnect(IOException cause, Set<String> previousFiles, CaptureInfo captureLocation) {
            super(cause);
            this.previousFiles = new HashSet<>(previousFiles);
            this.captureLocation = captureLocation;
        }
    }

    private static final class BatchCopy {
        final int cameraSession;
        final List<String> paths;
        final Uri folder;
        final PhotographerProfile photographer;
        volatile boolean stopping;
        int completed;
        int copied;

        BatchCopy(int cameraSession, List<String> paths, Uri folder, PhotographerProfile photographer) {
            this.cameraSession = cameraSession;
            this.paths = paths;
            this.folder = folder;
            this.photographer = photographer;
        }
    }

    private static final class BatchDelete {
        final int ticket;
        final List<String> paths;
        volatile boolean stopping;
        boolean finishing;
        int processed;
        int deleted;
        int failed;
        BatchDelete(int ticket,List<String> paths) { this.ticket=ticket;this.paths=Collections.unmodifiableList(new ArrayList<>(paths)); }
    }

    private static final class RawSaveRequest {
        final PreviewPhoto photo;
        final String path;

        RawSaveRequest(PreviewPhoto photo, String path) {
            this.photo = photo;
            this.path = path;
        }
    }
    private enum ReviewAction { CHECK_CARD, REFRESH_DASHBOARD, REMOTE_SHUTTER }
    private enum PreviewDestination { VIEWER, GALLERY, DASHBOARD }

    private static final class GalleryRequest {
        final GalleryAction action;
        final String path;

        GalleryRequest(GalleryAction action, String path) {
            this.action = action;
            this.path = path;
        }
    }

    private static final class PreviewPhoto {
        final File file;
        final String name;
        boolean saved;
        boolean rawSaved;
        File rawFile;
        String rawName;
        boolean actualPixelsAvailable;
        boolean rawPreview;
        boolean downloadedFromGallery;
        PhotoMetadata metadata = PhotoMetadata.EMPTY;
        Bitmap thumbnail;
        PhotoHistogram histogram;
        int width;
        int height;
        String cameraPath;
        int cameraSession;
        Location location;
        PhotoConditions conditions;
        boolean jpegExported;
        PhotographerProfile savedPhotographer;
        CompletableFuture<String> address = CompletableFuture.completedFuture(null);

        PreviewPhoto(File file, String name) {
            this.file = file;
            this.name = name;
        }

        String saveName() {
            return rawPreview ? name.substring(0, name.length() - 4) + "_preview.jpg" : name;
        }
    }

    private static final class DecodedPreview {
        final Bitmap bitmap;
        final boolean fullResolution;

        DecodedPreview(Bitmap bitmap, boolean fullResolution) {
            this.bitmap = bitmap;
            this.fullResolution = fullResolution;
        }
    }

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

    private final BroadcastReceiver usbAttachmentReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(intent.getAction())) {
                connectAttachedCamera();
            } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(intent.getAction())) {
                UsbDevice device = usbDevice(intent);
                if (device != null) {
                    attemptedUsbDevices.remove(device.getDeviceName());
                    if (device.equals(selectedDevice)) {
                        finishSession("Camera unplugged");
                    }
                }
            }
        }
    };

    @Override
    protected void attachBaseContext(android.content.Context context) { super.attachBaseContext(AppLanguage.wrap(context)); }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        usb = getSystemService(UsbManager.class);
        captureLocation = new CaptureLocation(this);
        captureWeather = new CaptureWeather();
        conditionsEnabled = getPreferences(MODE_PRIVATE).getBoolean(CONDITIONS_REPORT, false);
        photographerProfile = getPreferences(MODE_PRIVATE).getBoolean("photographer_enabled", false) ? readPhotographerProfile() : null;
        geotaggingEnabled = getPreferences(MODE_PRIVATE).getBoolean(GPS_GEOTAGGING, false);
        buildDashboard();
        updateGeotaggingButton();
        orientationChoice = getPreferences(MODE_PRIVATE).getInt(ORIENTATION, 0);
        if (orientationChoice < 0 || orientationChoice >= ORIENTATIONS.length) {
            orientationChoice = 0;
        }
        setRequestedOrientation(ORIENTATIONS[orientationChoice]);
        IntentFilter usbAttachments = new IntentFilter(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        usbAttachments.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(permissionReceiver, new IntentFilter(USB_PERMISSION), RECEIVER_NOT_EXPORTED);
            registerReceiver(usbAttachmentReceiver, usbAttachments, RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(permissionReceiver, new IntentFilter(USB_PERMISSION));
            registerReceiver(usbAttachmentReceiver, usbAttachments);
        }
        log("Android " + Build.VERSION.RELEASE + " · " + String.join(", ", Build.SUPPORTED_ABIS));
        String restore=state==null?getIntent().getStringExtra("language_restart_tab"):state.getString("language_restart_tab");
        getIntent().removeExtra("language_restart_tab");
        if("Settings".equals(restore)||"Guide".equals(restore)) showUtilityPage(restore);
        log("Supported EOS 5D modes: 04A9:3101 PC Connect · 04A9:3102 Print/PTP");
    }

    private void buildDashboard() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BLACK);
        getWindow().setStatusBarColor(BLACK);
        getWindow().setNavigationBarColor(BLACK);
        dashboard = new DashboardScrollView(this, this::refreshDashboard);
        dashboard.setFillViewport(true);
        root.addView(dashboard, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout page = column();
        page.setPadding(dp(PAGE_INSET), dp(SECTION_GAP), dp(PAGE_INSET), dp(SECTION_GAP));
        dashboard.addView(page);

        dashboardHero = new FrameLayout(this);
        dashboardHero.setBackground(surface(BLACK, BORDER, CARD_RADIUS));
        dashboardHero.setClipToOutline(true);
        dashboardBackdrop = new ImageView(this);
        dashboardBackdrop.setImageResource(R.drawable.dashboard_eos_5d);
        ColorMatrix exposure = new ColorMatrix(new float[]{
                1.18f, 0, 0, 0, 3,
                0, 1.18f, 0, 0, 3,
                0, 0, 1.18f, 0, 3,
                0, 0, 0, 1, 0
        });
        dashboardBackdrop.setColorFilter(new ColorMatrixColorFilter(exposure));
        dashboardBackdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        dashboardHero.addView(dashboardBackdrop, new FrameLayout.LayoutParams(-1, -1));
        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{BLACK, 0x80101216, 0x00101216}));
        dashboardHero.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        dashboardBackdropShade = new View(this);
        dashboardBackdropShade.setBackgroundColor(BLACK);
        dashboardBackdropShade.setAlpha(DISCONNECTED_BACKDROP_SHADE);
        dashboardHero.addView(dashboardBackdropShade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout titleBlock = column();
        titleBlock.setPadding(dp(16), dp(10), dp(16), dp(10));
        titleBlock.addView(heading("5D Link", HERO_TEXT));
        titleBlock.addView(label("EOS 5D photo receiver", 13, MUTED));
        dashboardHero.addView(titleBlock, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL));
        page.addView(dashboardHero, new LinearLayout.LayoutParams(-1, dp(148)));

        dashboardColumns = new LinearLayout(this);
        page.addView(dashboardColumns);
        connectionColumn = column();
        reviewColumn = column();
        dashboardColumns.addView(connectionColumn);
        dashboardColumns.addView(reviewColumn);

        LinearLayout connectionCard = card();
        LinearLayout connectionHeading = new LinearLayout(this);
        connectionHeading.setGravity(Gravity.CENTER_VERTICAL);
        dashboardConnection = heading("", TITLE_TEXT);
        dashboardConnection.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_camera, 0, 0, 0);
        dashboardConnection.setCompoundDrawablePadding(dp(10));
        dashboardConnection.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        connectionHeading.addView(dashboardConnection, new LinearLayout.LayoutParams(0, -2, 1));
        refreshProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        refreshProgress.setIndeterminateTintList(ColorStateList.valueOf(RED));
        refreshProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(dp(20), dp(20));
        progressParams.setMarginStart(dp(8));
        dashboardPulse = new ConnectionPulse(this);
        LinearLayout.LayoutParams pulseLayout=new LinearLayout.LayoutParams(dp(24),dp(24));
        pulseLayout.setMarginStart(dp(SPACE));
        connectionHeading.addView(dashboardPulse,pulseLayout);
        connectionHeading.addView(refreshProgress, progressParams);
        connectionCard.addView(connectionHeading);
        cameraCardSpace = label("", SMALL_TEXT, MUTED);
        cameraCardSpace.setPadding(0, dp(6), 0, 0);
        cameraBattery = label("", SMALL_TEXT, MUTED);
        cameraBattery.setPadding(0, dp(4), 0, 0);
        connectionCard.addView(cameraCardSpace);
        connectionCard.addView(cameraBattery);
        renderCameraTelemetry(null);
        status = label("Connect the EOS 5D via USB OTG", 14, MUTED);
        status.setPadding(0, dp(6), 0, 0);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        connectionCard.addView(status);
        addSection(connectionColumn, connectionCard);

        LinearLayout actions = new LinearLayout(this);
        connectButton = button("Connect", v -> connect());
        disconnectButton = button("Disconnect", v -> finishSession("Disconnect requested"));
        connectButton.setBackground(touchSurface(RED_SURFACE, RED_BORDER, BUTTON_RADIUS));
        disconnectButton.setVisibility(View.GONE);
        reviewButton = button("Check card", v -> requestReview(ReviewAction.CHECK_CARD));
        reviewButton.setVisibility(View.GONE);
        monitorButton = button("Full screen", v -> openDashboardPhoto());
        decorateButton(monitorButton, R.drawable.ic_expand);
        monitorButton.setVisibility(View.GONE);
        addAction(actions, connectButton);
        addAction(actions, disconnectButton);
        addAction(actions, reviewButton);
        addSection(connectionColumn, actions);
        remoteShutterButton = button("Shutter", v -> confirmRemoteShutter());
        remoteShutterButton.setMinimumHeight(dp(REVIEW_HEIGHT));
        remoteShutterButton.setPadding(dp(8), dp(10), dp(8), dp(10));
        remoteShutterButton.setBackground(touchSurface(RED_SURFACE, RED_BORDER, BUTTON_RADIUS));
        remoteShutterButton.setCompoundDrawablePadding(dp(4));
        reviewIcon(remoteShutterButton, R.drawable.ic_shutter_release, WHITE);
        remoteShutterButton.setVisibility(View.GONE);
        addSection(connectionColumn, remoteShutterButton);
        diagnosticsCard = card();
        diagnosticsButton = button("Connection diagnostics  ⌄", v -> toggleDiagnostics());
        diagnosticsButton.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        decorateButton(diagnosticsButton, R.drawable.ic_terminal);
        diagnosticsCard.addView(diagnosticsButton, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout logPanel = column();
        diagnosticsBody = logPanel;
        diagnosticsBody.setVisibility(View.GONE);
        Button copy = button("Copy log", v -> copyDiagnostics());
        decorateButton(copy, R.drawable.ic_copy);
        LinearLayout.LayoutParams copyLayout = new LinearLayout.LayoutParams(-2, -2);
        copyLayout.gravity = Gravity.END;
        copyLayout.topMargin = dp(8);
        logPanel.addView(copy, copyLayout);
        logView = new TextView(this);
        UiStyle.text(logView, SMALL_TEXT, WHITE, false);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setMovementMethod(new ScrollingMovementMethod());
        logView.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                view.getParent().requestDisallowInterceptTouchEvent(true);
            }
            return false;
        });
        logView.setPadding(dp(10), dp(8), dp(10), dp(8));
        logView.setBackground(surface(BLACK, BORDER, BUTTON_RADIUS));
        LinearLayout.LayoutParams logLayout = new LinearLayout.LayoutParams(-1, dp(144));
        logLayout.topMargin = dp(8);
        logPanel.addView(logView, logLayout);
        diagnosticsCard.addView(logPanel);

        photoCard = card();
        photoTitle = heading("Latest capture", TITLE_TEXT);
        photoCard.addView(photoTitle);
        LinearLayout captureActions = new LinearLayout(this);
        captureActions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        dashboardInfoButton = button("Info", v -> {
            PreviewPhoto photo = dashboardCapture();
            if (photo != null) {
                showPhotoInfo(photo);
            }
        });
        dashboardInfoButton.setVisibility(View.GONE);
        LinearLayout.LayoutParams infoLayout = new LinearLayout.LayoutParams(-2, -2);
        infoLayout.setMarginEnd(dp(REVIEW_GAP_DP));
        captureActions.addView(dashboardInfoButton, infoLayout);
        LinearLayout.LayoutParams monitorLayout = new LinearLayout.LayoutParams(-2, -2);
        monitorLayout.setMarginEnd(dp(REVIEW_GAP_DP));
        captureActions.addView(monitorButton, monitorLayout);
        Button orientation = button("", v -> chooseOrientation());
        orientation.setContentDescription("Screen orientation");
        orientation.setTooltipText("Screen orientation");
        orientation.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_orientation, 0, 0, 0);
        orientation.setPadding(dp(15), 0, dp(15), 0);
        LinearLayout.LayoutParams orientationParams = new LinearLayout.LayoutParams(dp(BUTTON_HEIGHT), dp(BUTTON_HEIGHT));
        captureActions.addView(orientation, orientationParams);
        LinearLayout.LayoutParams captureActionsLayout = new LinearLayout.LayoutParams(-1, -2);
        captureActionsLayout.topMargin = dp(REVIEW_GAP_DP);
        photoCard.addView(captureActions, captureActionsLayout);
        photoShootingMode = label("", 13, MUTED);
        photoShootingMode.setVisibility(View.GONE);
        photoCard.addView(photoShootingMode);
        photoExposure = exposureRow(photoCard);
        dashboardPhoto = new ImageView(this);
        dashboardPhoto.setScaleType(ImageView.ScaleType.FIT_CENTER);
        dashboardPhoto.setBackground(surface(BLACK, BORDER, 12));
        dashboardPhoto.setClipToOutline(true);
        dashboardPhoto.setVisibility(View.GONE);
        dashboardPhoto.setContentDescription("Open photo full screen");
        dashboardPhoto.setOnClickListener(v -> openDashboardPhoto());
        addSection(photoCard, dashboardPhoto);
        emptyPhoto = label("Shoot in PC Connect to receive your first JPEG.", 14, MUTED);
        emptyPhoto.setGravity(Gravity.CENTER);
        emptyPhoto.setMinHeight(dp(112));
        photoCard.addView(emptyPhoto, new LinearLayout.LayoutParams(-1, -2));
        addSection(reviewColumn, photoCard);
        cameraGallery = new CameraGalleryView(this, button("Back", v -> showDashboard()),
                button("Load from camera", v -> requestGallery(GalleryAction.LIST, null)),
                this::selectGalleryPhoto, this::galleryThumbnail, this::queueVisibleThumbnails);
        cameraGallery.addCopyControls(button("Select", null), button("Copy", null),
                button("Stop", v -> stopBatchCopy()), this::requestBatchCopy);
        Button deleteSelected=button("Delete",null);
        deleteSelected.setTextColor(RED);
        cameraGallery.addDeleteControls(deleteSelected,this::confirmBatchDelete);
        cameraGallery.setBackgroundColor(BLACK);
        cameraGallery.setVisibility(View.GONE);
        root.addView(cameraGallery, new FrameLayout.LayoutParams(-1, -1));
        layoutDashboard(getResources().getConfiguration());

        fullscreen = new FrameLayout(this);
        fullscreen.setBackgroundColor(Color.BLACK);
        fullscreen.setVisibility(View.GONE);
        root.addView(fullscreen, new FrameLayout.LayoutParams(-1, -1));

        preview = new ZoomImageView(this, this::browsePhoto, this::updateZoomButton);
        preview.setOnClickListener(v -> setMonitorControlsVisible(!monitorControlsVisible));
        fullscreen.addView(preview, new FrameLayout.LayoutParams(-1, -1));

        monitorStatus = label("", 20, MUTED);
        monitorStatus.setGravity(Gravity.CENTER);
        monitorStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        fullscreen.addView(monitorStatus, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        LinearLayout monitorHeader = new LinearLayout(this);
        monitorHeader.setGravity(Gravity.CENTER_VERTICAL);
        monitorBackButton = button("Dashboard", v -> showDashboard());
        monitorBackButton.setContentDescription("Return to dashboard");

        decorateButton(monitorBackButton, R.drawable.ic_review_back);
        monitorHeader.addView(monitorBackButton);
        monitorGalleryButton = button("Gallery", v -> showGallery());
        monitorGalleryButton.setContentDescription("Open gallery grid");
        LinearLayout.LayoutParams galleryLayout = new LinearLayout.LayoutParams(-2, -2);
        galleryLayout.setMarginStart(dp(REVIEW_GAP_DP));
        monitorHeader.addView(monitorGalleryButton, galleryLayout);
        FrameLayout connectionSlot = new FrameLayout(this);
        LinearLayout.LayoutParams connectionLayout = new LinearLayout.LayoutParams(0, -2, 1);
        connectionLayout.setMarginStart(dp(REVIEW_GAP_DP));
        monitorHeader.addView(connectionSlot, connectionLayout);
        connectionIndicator = label("", 12, WHITE);
        connectionIndicator.setSingleLine(true);
        connectionIndicator.setEllipsize(TextUtils.TruncateAt.END);
        connectionIndicator.setBackground(surface(GRAPHITE, BORDER, BUTTON_RADIUS));
        connectionIndicator.setPadding(dp(9), dp(5), dp(9), dp(5));
        connectionIndicator.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout indicatorGroup=new LinearLayout(this);
        indicatorGroup.setGravity(Gravity.CENTER_VERTICAL);
        viewerPulse=new ConnectionPulse(this);
        indicatorGroup.addView(viewerPulse,new LinearLayout.LayoutParams(dp(20),dp(24)));
        indicatorGroup.addView(connectionIndicator,new LinearLayout.LayoutParams(-2,-2));
        connectionSlot.addView(indicatorGroup,new FrameLayout.LayoutParams(-2,-2,Gravity.END));
        showConnectionState("Camera disconnected");
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        fullscreen.addView(monitorHeader, top);

        LinearLayout footer = column();
        footer.setGravity(Gravity.CENTER_HORIZONTAL);
        monitorExposure = exposureRow(footer);

        historyControls = new LinearLayout(this);
        historyControls.setGravity(Gravity.CENTER_VERTICAL);
        olderButton = reviewArrow("Older photo", R.drawable.ic_review_older, v -> browsePhoto(-1));
        historyControls.addView(olderButton);
        photoPosition = label("", 12, WHITE);
        photoPosition.setGravity(Gravity.CENTER);
        photoPosition.setMaxLines(2);
        photoPosition.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        photoPosition.setBackground(surface(GRAPHITE, BORDER, BUTTON_RADIUS));
        photoPosition.setPadding(dp(10), dp(5), dp(10), dp(5));
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-2, -2);
        position.setMarginStart(dp(REVIEW_GAP_DP));
        position.setMarginEnd(dp(REVIEW_GAP_DP));
        historyControls.addView(photoPosition, position);
        newerButton = reviewArrow("Newer photo", R.drawable.ic_review_newer, v -> browsePhoto(1));
        historyControls.addView(newerButton);
        footer.addView(historyControls, new LinearLayout.LayoutParams(-2, -2));

        monitorControls = new ReviewDock(this);
        monitorControls.setGravity(Gravity.CENTER);
        int dockPadding = dp(REVIEW_GAP_DP);
        monitorControls.setPadding(dockPadding, dockPadding, dockPadding, dockPadding);
        monitorControls.setBackground(surface(GRAPHITE, BORDER, DOCK_RADIUS));
        zoomButton = reviewAction("100%", R.drawable.ic_review_zoom, WHITE, v -> preview.toggleActualPixels());
        zoomButton.setContentDescription("Zoom to actual pixels");
        zoomButton.setVisibility(View.GONE);
        addReviewAction(zoomButton);
        saveButton = reviewAction("Save JPEG", R.drawable.ic_review_save, WHITE, v -> saveDisplayedPhoto(SaveFormat.JPEG));
        saveButton.setVisibility(View.GONE);
        addReviewAction(saveButton);
        saveRawButton = reviewAction("Save RAW", R.drawable.ic_review_save, WHITE, v -> saveDisplayedPhoto(SaveFormat.RAW));
        saveRawButton.setVisibility(View.GONE);
        addReviewAction(saveRawButton);
        infoButton = reviewAction("Info", R.drawable.ic_review_info, WHITE, v -> showPhotoInfo());
        infoButton.setVisibility(View.GONE);
        addReviewAction(infoButton);
        deleteButton = reviewAction("Delete", R.drawable.ic_review_delete, RED, v -> confirmCardDelete());
        deleteButton.setVisibility(View.GONE);
        addReviewAction(deleteButton);
        LinearLayout.LayoutParams dock = new LinearLayout.LayoutParams(-1, -2);
        dock.topMargin = dp(REVIEW_GAP_DP);
        footer.addView(monitorControls, dock);

        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        fullscreen.addView(footer, bottom);
        top.setMargins(dp(12), dp(8), dp(12), 0);
        bottom.setMargins(dp(8), 0, dp(8), dp(8));
        fullscreen.setOnApplyWindowInsetsListener((view, insets) -> {
            applyReviewInsets(insets, monitorHeader, footer);
            return insets;
        });
        setMonitorControlsVisible(false);
        buildMainNavigation();
        setContentView(root);
    }

    private void buildMainNavigation() {
        settingsPage = new ScrollView(this);
        settingsPage.setFillViewport(true);
        LinearLayout settings = column();
        settings.setPadding(dp(PAGE_INSET), dp(SECTION_GAP), dp(PAGE_INSET), dp(SECTION_GAP));
        settings.addView(heading("Settings", TITLE_TEXT));
        LinearLayout language = card();
        language.addView(heading("App language", SUBTITLE_TEXT));
        addSection(language, label("English · Русский · العربية", BODY_TEXT, MUTED));
        languageButton = button("Language · " + AppLanguage.NAMES[java.util.Arrays.asList(AppLanguage.CODES).indexOf(AppLanguage.selected(this))], v -> showLanguageSettings());
        addSection(language, languageButton);
        addSection(language, label("Language changes apply automatically after the current camera operation and file saves finish.", SMALL_TEXT, MUTED));
        addSection(settings, language);
        addSection(settings, label("Choose what to include with your photographs.", BODY_TEXT, MUTED));
        LinearLayout location = card();
        location.addView(heading("Location", SUBTITLE_TEXT));
        addSection(location, label("Add GPS coordinates and an address to JPEG copies saved to your phone.", BODY_TEXT, MUTED));
        geotaggingButton = button("", v -> showGeotaggingSettings());
        addSection(location, geotaggingButton);
        addSection(settings, location);
        LinearLayout conditions = card();
        conditions.addView(heading("Photography conditions", SUBTITLE_TEXT));
        addSection(conditions, label("Record capture time, location, sun position and weather for new captures. Weather uses your internet connection.", BODY_TEXT, MUTED));
        conditionsButton = button("", v -> showConditionsSettings());
        addSection(conditions, conditionsButton);
        addSection(settings, conditions);
        LinearLayout author = card();
        author.addView(heading("Photographer & copyright", SUBTITLE_TEXT));
        addSection(author, label("Add your name, copyright notice and contact information to saved JPEGs.", BODY_TEXT, MUTED));
        photographerButton = button("", v -> showPhotographerSettings());
        addSection(author, photographerButton);
        addSection(settings, author);
        addSection(settings, diagnosticsCard);
        settingsPage.addView(settings);
        settingsPage.setVisibility(View.GONE);
        root.addView(settingsPage, new FrameLayout.LayoutParams(-1, -1));
        updateGeotaggingButton();
        updateConditionsButton();
        updatePhotographerButton();

        guidePage = new QuickReferenceView(this);
        guidePage.setVisibility(View.GONE);
        root.addView(guidePage, new FrameLayout.LayoutParams(-1, -1));
        bottomNavigation = new LinearLayout(this);
        bottomNavigation.setOrientation(LinearLayout.VERTICAL);
        bottomNavigation.setBackgroundColor(BLACK);
        View line = new View(this);
        line.setBackgroundColor(BORDER);
        bottomNavigation.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(dp(SPACE_SMALL), dp(SPACE_SMALL), dp(SPACE_SMALL), dp(SPACE_SMALL));
        bottomNavigation.addView(tabs, new LinearLayout.LayoutParams(-1, -2));
        String[] names = {"Capture", "Gallery", "Guide", "Settings"};
        int[] icons = {R.drawable.ic_camera, R.drawable.ic_nav_gallery, R.drawable.ic_nav_guide, R.drawable.ic_nav_settings};
        int height = Math.max(56, Math.round(44 + 12 * getResources().getConfiguration().fontScale));
        for (int i = 0; i < names.length; i++) {
            String tab = names[i];
            Button action = button(tab, v -> {
                if (tab.equals("Capture")) showDashboard();
                else if (tab.equals("Gallery")) showGallery();
                else showUtilityPage(tab);
            });
            action.setTag(tab);
            action.setMinimumWidth(0);
            action.setMinWidth(0);
            action.setMaxLines(1);
            action.setTextSize(SMALL_TEXT);
            action.setPadding(dp(SPACE_SMALL), dp(SPACE_SMALL), dp(SPACE_SMALL), dp(SPACE_SMALL));
            action.setCompoundDrawablePadding(dp(SPACE_SMALL));
            action.setBackground(new RippleDrawable(ColorStateList.valueOf(0x28ffffff), null, null));
            reviewIcon(action, icons[i], MUTED);
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, dp(height), 1);
            cell.setMarginStart(dp(SPACE_SMALL));
            cell.setMarginEnd(dp(SPACE_SMALL));
            tabs.addView(action, cell);
            navigationButtons.add(action);
        }
        root.addView(bottomNavigation, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        for (View page : new View[]{dashboard, cameraGallery, settingsPage, guidePage}) {
            FrameLayout.LayoutParams layout = (FrameLayout.LayoutParams) page.getLayoutParams();
            layout.bottomMargin = dp(height + SPACE + 1);
            page.setLayoutParams(layout);
        }
        updateNavigation("Capture");
    }

    private void updateNavigation(String selected) {
        selectedTab = selected;
        bottomNavigation.setVisibility(View.VISIBLE);
        settingsPage.setVisibility(selected.equals("Settings") ? View.VISIBLE : View.GONE);
        guidePage.setVisibility(selected.equals("Guide") ? View.VISIBLE : View.GONE);
        for (Button button : navigationButtons) {
            boolean active = selected.equals(button.getTag());
            button.setSelected(active);
            button.setTextColor(active ? RED : MUTED);
            button.setCompoundDrawableTintList(ColorStateList.valueOf(active ? RED : MUTED));
            button.setContentDescription(button.getText() + " " + AppText.ui(this,"tab") + (active ? ", " + AppText.ui(this,"selected") : ""));
        }
    }

    private void showUtilityPage(String tab) {
        cancelPhotoOpen();
        gridOpen = false;
        cameraGallery.pauseThumbnails();
        fullscreen.setVisibility(View.GONE);
        dashboard.setVisibility(View.GONE);
        cameraGallery.setVisibility(View.GONE);
        updateNavigation(tab);
        restoreSystemBars();
    }

    private void showLanguageSettings() {
        int selected = java.util.Arrays.asList(AppLanguage.CODES).indexOf(AppLanguage.selected(this));
        new InterfaceDialog(this).setTitle("App language")
                .setSingleChoiceItems(AppLanguage.NAMES, selected, (dialog, choice) -> {
                    String code = AppLanguage.CODES[choice];
                    if (code.equals(AppLanguage.selected(this))) { dialog.dismiss(); return; }
                    AppLanguage.save(this, code);
                    languageButton.setText("Language · " + AppLanguage.NAMES[choice]);
                    dialog.dismiss();
                    languageRestartPending=true;
                    languageButton.setEnabled(false);
                    Toast.makeText(this,AppText.ui(this,"Applying language after the current operation…"),Toast.LENGTH_SHORT).show();
                    maybeRestartForLanguage();
                }).setNegativeButton("Cancel", null).show();
    }

    private boolean shouldCloseForLanguage() {
        return languageRestartPending && reviewRequested.get()==null && galleryRequest.get()==null
                && rawSaveRequest.get()==null && batchCopy.get()==null && batchDelete.get()==null;
    }

    private void maybeRestartForLanguage() {
        main.removeCallbacks(languageRestartCheck);
        if (!languageRestartPending || destroyed || languageRecreating) return;
        if (cameraWorkers.get()>0 || savingPhoto!=null || choosingDestination || loadingPhoto!=null
                || batchCopy.get()!=null || batchDelete.get()!=null) {
            main.postDelayed(languageRestartCheck,100);
            return;
        }
        languageRecreating=true;
        clearPermissionRequest();
        selectedDevice=null;
        showConnectionState("Camera disconnected");
        getIntent().putExtra("language_restart_tab",selectedTab);
        recreate();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if(languageRestartPending) state.putString("language_restart_tab",selectedTab);
    }

    private void cameraActivity(int ticket,boolean active) {
        post(ticket,()-> {
            dashboardPulse.activity(active);
            viewerPulse.activity(active);
            cameraGallery.cameraActivity(active);
        });
    }

    private void chooseOrientation() {
        new InterfaceDialog(this)
                .setTitle("Screen orientation")
                .setSingleChoiceItems(new String[]{"Automatic", "Portrait orientation", "Landscape orientation"}, orientationChoice, (dialog, choice) -> {
                    orientationChoice = choice;
                    getPreferences(MODE_PRIVATE).edit().putInt(ORIENTATION, choice).apply();
                    dialog.dismiss();
                    setRequestedOrientation(ORIENTATIONS[choice]);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showGeotaggingSettings() {
        AlertDialog.Builder dialog = new InterfaceDialog(this)
                .setTitle("GPS geotagging")
                .setMessage("Use your phone’s location for new camera captures. Save embeds the coordinates "
                        + "and an address if Android can look it up. Address lookup may use the internet. "
                        + "Turn this off before saving to leave the location out of the copy.")
                .setNegativeButton("Cancel", null);
        if (geotaggingEnabled) {
            dialog.setPositiveButton("Turn off", (view, which) -> setGeotaggingEnabled(false));
        } else {
            dialog.setPositiveButton("Turn on", (view, which) -> {
                if (captureLocation.hasPermission()) {
                    setGeotaggingEnabled(true);
                } else {
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION_PERMISSION);
                }
            });
        }
        dialog.show();
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == CONDITIONS_LOCATION_PERMISSION) {
            if (captureLocation.hasPermission()) {
                setConditionsEnabled(true);
            } else {
                Toast.makeText(this, AppText.ui(this, "Location permission was not granted"), Toast.LENGTH_SHORT).show();
            }
        }
        if (request == LOCATION_PERMISSION) {
            if (captureLocation.hasPermission()) {
                setGeotaggingEnabled(true);
            } else {
                Toast.makeText(this, AppText.ui(this, "Location permission was not granted"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void setGeotaggingEnabled(boolean enabled) {
        geotaggingEnabled = enabled;
        getPreferences(MODE_PRIVATE).edit().putBoolean(GPS_GEOTAGGING, enabled).apply();
        updateLocationTracking();
        updateGeotaggingButton();
    }

    private void updateLocationTracking() {
        if ((geotaggingEnabled || conditionsEnabled) && foreground && captureSession) {
            captureLocation.start();
        } else {
            captureLocation.stop();
        }
    }

    private void showConditionsSettings() {
        AlertDialog.Builder settings = new InterfaceDialog(this)
                .setTitle("Photography conditions")
                .setMessage("Record location, sun position and weather for new captures. "
                        + "Weather lookup sends rounded coordinates and the capture date to Open-Meteo over the internet. "
                        + "Weather is an hourly model estimate. Capture time comes from your phone. "
                        + "Save JPEG embeds the report in XMP metadata, including location. "
                        + "Compatible metadata tools can read it. Turn this off before saving to omit the report.")
                .setNegativeButton("Cancel", null);
        if (conditionsEnabled) {
            settings.setPositiveButton("Turn off", (dialog, which) -> setConditionsEnabled(false));
        } else {
            settings.setPositiveButton("Turn on", (dialog, which) -> {
                if (captureLocation.hasPermission()) {
                    setConditionsEnabled(true);
                } else {
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION}, CONDITIONS_LOCATION_PERMISSION);
                }
            });
        }
        settings.show();
    }

    private void setConditionsEnabled(boolean enabled) {
        conditionsEnabled = enabled;
        getPreferences(MODE_PRIVATE).edit().putBoolean(CONDITIONS_REPORT, enabled).apply();
        updateLocationTracking();
        updateConditionsButton();
    }

    private void updateConditionsButton() {
        conditionsButton.setText(conditionsEnabled ? "Conditions report  ·  On" : "Conditions report  ·  Off");
    }

    private PhotographerProfile readPhotographerProfile() {
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        return new PhotographerProfile(prefs.getString("photographer_name", ""),
                prefs.getString("photographer_copyright", ""), prefs.getString("photographer_email", ""),
                prefs.getString("photographer_phone", ""), prefs.getString("photographer_website", ""));
    }

    private void updatePhotographerButton() {
        photographerButton.setText(photographerProfile == null
                ? "Photographer information  ·  Off" : "Photographer information  ·  On");
    }

    private void showPhotographerSettings() {
        PhotographerProfile stored = readPhotographerProfile();
        LinearLayout content = column();
        content.setPadding(dp(20), dp(8), dp(20), dp(16));
        Switch enabled = new Switch(this);
        enabled.setText(AppText.ui(this,"Embed in saved JPEGs"));
        UiStyle.text(enabled, BODY_TEXT, WHITE, false);
        enabled.setChecked(photographerProfile != null);
        enabled.setMinHeight(dp(48));
        content.addView(enabled);
        TextView explanation = label("Applies to Save JPEG and gallery copies, including older photos you select. "
                + "Filled fields replace existing attribution; blank fields keep it. "
                + "Contact details will be readable by anyone with the saved JPEG. "
                + "Unicode uses XMP/IPTC Core; ASCII name and copyright also use EXIF. RAW copies keep their original metadata.", SMALL_TEXT, MUTED);
        addSection(content, explanation);
        String[] titles = {"Photographer name", "Copyright notice", "Contact email", "Contact phone", "Contact website"};
        String[] values = {stored.name, stored.copyright, stored.email, stored.phone, stored.website};
        EditText[] fields = new EditText[titles.length];
        for (int i = 0; i < fields.length; i++) {
            addSection(content, label(titles[i], SMALL_TEXT, MUTED));
            EditText field = new EditText(this);
            field.setText(values[i]);
            field.setTextColor(WHITE);
            UiStyle.input(field);
            field.setSingleLine(true);
            field.setSelectAllOnFocus(false);
            field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(512)});
            field.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                    | (i == 2 ? android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                    : i == 4 ? android.text.InputType.TYPE_TEXT_VARIATION_URI : android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
            field.setMinimumHeight(dp(48));
            content.addView(field, new LinearLayout.LayoutParams(-1, -2));
            fields[i] = field;
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        AlertDialog dialog = new InterfaceDialog(this).setTitle("Photographer & copyright")
                .setView(scroll).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String[] entered = new String[fields.length];
            for (int i = 0; i < fields.length; i++) {
                entered[i] = fields[i].getText().toString().trim();
                for (int j = 0; j < entered[i].length(); j++) {
                    if (Character.isISOControl(entered[i].charAt(j))) {
                        fields[i].setError(AppText.ui(this,"Remove control characters"));
                        return;
                    }
                }
            }
            PhotographerProfile profile = new PhotographerProfile(entered[0], entered[1], entered[2], entered[3], entered[4]);
            if (enabled.isChecked() && profile.isEmpty()) {
                fields[0].setError(AppText.ui(this,"Enter at least one field or turn this option off"));
                return;
            }
            android.content.SharedPreferences.Editor prefs = getPreferences(MODE_PRIVATE).edit();
            String[] keys = {"name", "copyright", "email", "phone", "website"};
            for (int i = 0; i < keys.length; i++) prefs.putString("photographer_" + keys[i], entered[i]);
            prefs.putBoolean("photographer_enabled", enabled.isChecked()).apply();
            photographerProfile = enabled.isChecked() ? profile : null;
            updatePhotographerButton();
            updateSaveButton();
            dialog.dismiss();
        }));
        dialog.show();
    }

    private CaptureInfo captureInfo() {
        Location fix = captureLocation.snapshot();
        long time = System.currentTimeMillis();
        PhotoConditions report = conditionsEnabled ? new PhotoConditions(time, fix,
                captureWeather.request(fix, time, false)) : null;
        return new CaptureInfo(fix, report);
    }

    private void updateGeotaggingButton() {
        geotaggingButton.setText(geotaggingEnabled && captureLocation.hasPermission()
                ? "GPS geotagging  ·  On" : "GPS geotagging  ·  Off");
    }

    @Override
    protected void onResume() {
        super.onResume();
        foreground = true;
        if (conditionsEnabled && !captureLocation.hasPermission()) {
            setConditionsEnabled(false);
        }
        if (geotaggingEnabled && !captureLocation.hasPermission()) {
            setGeotaggingEnabled(false);
        } else {
            updateLocationTracking();
        }
        connectAttachedCamera();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(intent.getAction())) {
            connectAttachedCamera();
        }
    }

    @Override
    protected void onPause() {
        foreground = false;
        captureLocation.stop();
        super.onPause();
    }

    private void setMonitorControlsVisible(boolean visible) {
        monitorControlsVisible = visible;
        updateHistoryControls();
    }

    private void applyReviewInsets(WindowInsets insets, View header, View footer) {
        int left = 0;
        int right = 0;
        int top = 0;
        int bottom = 0;
        if (Build.VERSION.SDK_INT >= 30) {
            Insets safe = insets.getInsets(WindowInsets.Type.displayCutout()
                    | WindowInsets.Type.mandatorySystemGestures());
            left = safe.left;
            right = safe.right;
            top = safe.top;
            bottom = safe.bottom;
        } else if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
            left = insets.getDisplayCutout().getSafeInsetLeft();
            right = insets.getDisplayCutout().getSafeInsetRight();
            top = insets.getDisplayCutout().getSafeInsetTop();
            bottom = insets.getDisplayCutout().getSafeInsetBottom();
        }
        FrameLayout.LayoutParams headerParams = (FrameLayout.LayoutParams) header.getLayoutParams();
        if (headerParams.leftMargin != dp(12) + left || headerParams.rightMargin != dp(12) + right
                || headerParams.topMargin != dp(8) + top) {
            headerParams.setMargins(dp(12) + left, dp(8) + top, dp(12) + right, 0);
            header.setLayoutParams(headerParams);
        }
        FrameLayout.LayoutParams footerParams = (FrameLayout.LayoutParams) footer.getLayoutParams();
        if (footerParams.leftMargin != dp(8) + left || footerParams.rightMargin != dp(8) + right
                || footerParams.bottomMargin != dp(8) + bottom) {
            footerParams.setMargins(dp(8) + left, 0, dp(8) + right, dp(8) + bottom);
            footer.setLayoutParams(footerParams);
        }
    }

    private void showConnectionState(String message) {
        boolean connected = message.startsWith("Camera connected");
        if (backdropConnected != connected) {
            backdropConnected = connected;
            dashboardBackdropShade.animate().cancel();
            dashboardBackdropShade.animate()
                    .alpha(connected ? 0f : DISCONNECTED_BACKDROP_SHADE)
                    .setDuration(480)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
        String indicator = connected ? message.replace("Camera connected", "Connected")
                : message.equals("Camera disconnected") ? "Disconnected" : message;
        connectionIndicator.setText(indicator);
        connectionIndicator.setContentDescription(message);
        boolean connecting = message.startsWith("Connecting");
        ConnectionPulse.State pulseState=connected?ConnectionPulse.State.CONNECTED:connecting?ConnectionPulse.State.CONNECTING:ConnectionPulse.State.DISCONNECTED;
        if(dashboardPulse!=null) dashboardPulse.state(pulseState);
        if(viewerPulse!=null) viewerPulse.state(pulseState);
        if(cameraGallery!=null) cameraGallery.connectionState(pulseState);
        dashboardConnection.setText(connected ? "EOS 5D connected" : message);
        disconnectButton.setText(connecting ? "Cancel" : "Disconnect");
        int color = connected ? GREEN : connecting ? WHITE : MUTED;
        connectionIndicator.setTextColor(color);
        dashboardConnection.setTextColor(color);
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        layoutDashboard(configuration);
    }

    private void layoutDashboard(Configuration configuration) {
        boolean wide = configuration.screenWidthDp >= 620;
        float typeAllowance = 72 * Math.max(0, configuration.fontScale - 1);
        dashboardHero.getLayoutParams().height = dp((wide ? 132 : 148) + typeAllowance);
        dashboardHero.requestLayout();
        dashboardBackdrop.setScaleType(wide ? ImageView.ScaleType.FIT_END : ImageView.ScaleType.CENTER_CROP);
        dashboardColumns.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        connectionColumn.setLayoutParams(wide
                ? new LinearLayout.LayoutParams(0, -2, 2) : new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams reviewLayout = wide
                ? new LinearLayout.LayoutParams(0, -2, 3) : new LinearLayout.LayoutParams(-1, -2);
        reviewLayout.setMarginStart(wide ? dp(14) : 0);
        reviewColumn.setLayoutParams(reviewLayout);
        int imageHeight = wide ? Math.max(165, configuration.screenHeightDp - 205)
                : Math.min(310, Math.max(160, configuration.screenWidthDp * 2 / 3));
        dashboardPhoto.getLayoutParams().height = dp(imageHeight);
        dashboardPhoto.requestLayout();
    }

    private void refreshDashboard() {
        if (selectedDevice == null) {
            updateStatus(findCamera(false) == null ? "No supported EOS 5D detected" : "EOS 5D detected · tap Connect");
            return;
        }
        if (reviewButton.isShown() && reviewButton.isEnabled()) {
            requestReview(ReviewAction.REFRESH_DASHBOARD);
        }
    }

    private void requestReview(ReviewAction action) {
        if(languageRestartPending) return;
        if (remoteShutterInProgress || !reviewRequested.compareAndSet(null, action)) {
            return;
        }
        if (action == ReviewAction.REFRESH_DASHBOARD || (selectedDevice != null
                && selectedDevice.getProductId() == PTP_PID)) {
            reviewButton.setEnabled(false);
            updateStatus("Reading CF card…");
        }
        if (action == ReviewAction.REFRESH_DASHBOARD) {
            refreshProgress.setVisibility(View.VISIBLE);
        }
        log(action == ReviewAction.REFRESH_DASHBOARD ? "Dashboard refresh requested" : "Manual CF card check requested");
    }

    private boolean canRequestRemoteShutter() {
        return selectedDevice != null && selectedDevice.getProductId() == PC_CONNECT_PID
                && captureSession && remoteShutterButton.isShown() && !remoteShutterInProgress
                && reviewRequested.get() == null && reviewButton.isEnabled()
                && cameraGallery.canRequest() && batchCopy.get() == null && savingPhoto == null;
    }

    private void confirmRemoteShutter() {
        if(languageRestartPending) return;
        if (!canRequestRemoteShutter()) {
            Toast.makeText(this, AppText.ui(this, "Wait for the current camera operation to finish"), Toast.LENGTH_SHORT).show();
            return;
        }
        int ticket = generation;
        new InterfaceDialog(this)
                .setTitle("Release shutter?")
                .setMessage("This will trigger one shot on the EOS 5D and save it to the CF card.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Take photo", (dialog, which) -> {
                    if (isCurrent(ticket) && canRequestRemoteShutter()
                            && reviewRequested.compareAndSet(null, ReviewAction.REMOTE_SHUTTER)) {
                        remoteShutterInProgress = true;
                        reviewButton.setEnabled(false);
                        remoteShutterButton.setEnabled(false);
                        updateStatus("Sending remote shutter command…");
                    }
                })
                .show();
    }

    private void finishRemoteShutter(String message) {
        remoteShutterInProgress = false;
        remoteShutterButton.setEnabled(true);
        reviewButton.setEnabled(true);
        updateStatus(message);
        if (fullscreen.isShown()) {
            Toast.makeText(this, AppText.ui(this, message), Toast.LENGTH_SHORT).show();
        }
    }

    private void finishDashboardRefresh(String message) {
        refreshProgress.setVisibility(View.GONE);
        reviewButton.setEnabled(true);
        if (message == null) {
            log("Dashboard refresh complete");
        }
        updateStatus(message);
    }

    private UsbDevice findCamera(boolean logOtherCanon) {
        for (UsbDevice device : usb.getDeviceList().values()) {
            if (device.getVendorId() != CANON_VID) {
                continue;
            }
            if (isSupportedCamera(device)) {
                return device;
            }
            if (logOtherCanon) {
                log(String.format(Locale.US, "Other Canon USB device %04X:%04X", CANON_VID, device.getProductId()));
            }
        }
        return null;
    }

    private static boolean isSupportedCamera(UsbDevice device) {
        return device.getVendorId() == CANON_VID
                && (device.getProductId() == PC_CONNECT_PID || device.getProductId() == PTP_PID);
    }

    private void connectAttachedCamera() {
        if (!foreground || selectedDevice != null || languageRestartPending) {
            return;
        }
        Map<String, UsbDevice> attached = usb.getDeviceList();
        attemptedUsbDevices.retainAll(attached.keySet());
        for (UsbDevice device : attached.values()) {
            if (isSupportedCamera(device) && !attemptedUsbDevices.contains(device.getDeviceName())) {
                log("EOS 5D detected automatically");
                connect(device);
                return;
            }
        }
    }

    private void connect() {
        UsbDevice candidate = findCamera(true);
        if (candidate == null) {
            updateStatus("No supported EOS 5D detected");
            return;
        }
        connect(candidate);
    }

    private void connect(UsbDevice candidate) {
        if (selectedDevice != null || languageRestartPending) {
            return;
        }
        attemptedUsbDevices.add(candidate.getDeviceName());
        ++generation;
        selectedDevice = candidate;
        setConnecting(true);
        showConnectionState("Connecting to camera…");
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
        cameraWorkers.incrementAndGet();
        worker.execute(() -> {
            try { runSession(ticket,device); }
            finally { cameraWorkers.decrementAndGet();main.post(this::maybeRestartForLanguage); }
        });
    }

    private void runSession(int ticket, UsbDevice device) {
        RemoteReconnect recovery = null;
        while (isCurrent(ticket)) {
            try {
                runCameraConnection(ticket, device, recovery);
                return;
            } catch (RemoteReconnect cleanup) {
                recovery = cleanup;
                post(ticket, () -> {
                    captureSession = false;
                    updateLocationTracking();
                    showConnectionState("Connecting to camera…");
                    updateStatus("Reopening camera after remote shutter…");
                });
            } catch (IOException | RuntimeException | LinkageError e) {
                String detail = recovery == null ? "Connection stopped: " : "Could not reopen camera: ";
                post(ticket, () -> finishSession(detail + e.getMessage()));
                return;
            }
        }
    }

    private void runCameraConnection(int ticket, UsbDevice device, RemoteReconnect recovery) throws IOException {
        cameraThumbnailUnsupported = false;
        UsbDeviceConnection connection = usb.openDevice(device);
        if (connection == null) {
            throw new IOException("Android could not open the authorized USB device");
        }
        postLog(ticket, "Android USB permission granted and device opened");
        try (CameraSession camera = openCameraSession(ticket,connection,device)) {
            camera.setActivityListener(active -> cameraActivity(ticket,active));
            if (!isCurrent(ticket)) {
                return;
            }
            post(ticket, () -> showConnectionState("Camera connected · " + modeName(device)));
            if (device.getProductId() == PTP_PID) {
                reviewPtp(ticket, camera);
            } else {
                post(ticket, () -> {
                    captureSession = true;
                    updateLocationTracking();
                    updateStatus("Camera responded. Reading CF card.");
                });
                watch(ticket, camera, recovery);
            }
        }
    }

    private CameraSession openCameraSession(int ticket,UsbDeviceConnection connection,UsbDevice device) throws IOException {
        cameraActivity(ticket,true);
        try {
            return new CameraSession(connection,device.getProductId(),getApplicationInfo().nativeLibraryDir,
                    getFilesDir().getAbsolutePath(),message->postLog(ticket,message));
        } finally { cameraActivity(ticket,false); }
    }

    private void reviewPtp(int ticket, CameraSession camera) {
        String reviewStatus = "Print/PTP · review only · use PC Connect to shoot";
        postStatus(ticket, "Print/PTP connected · checking storage");
        readCameraTelemetry(ticket, camera, false);
        post(ticket, () -> {
            reviewButton.setEnabled(true);
            reviewButton.setVisibility(View.VISIBLE);
            cameraGallery.setConnected();
            updateStatus(reviewStatus);
        });

        Set<String> reportedFailures = new HashSet<>();
        while (isCurrent(ticket)) {
            if (shouldCloseForLanguage()) return;
            serviceGalleryRequest(ticket, camera, reportedFailures);
            if (!isCurrent(ticket)) {
                return;
            }
            ReviewAction action = reviewRequested.getAndSet(null);
            if (action == null) {
                SystemClock.sleep(100);
                continue;
            }
            boolean refresh = action == ReviewAction.REFRESH_DASHBOARD;
            PreviewDestination destination = refresh ? PreviewDestination.DASHBOARD : PreviewDestination.VIEWER;
            String result = reviewStatus;
            try {
                postLog(ticket, "Reading JPEGs from the CF card");
                String[] captures = camera.scanCaptures();
                updateRawPaths(ticket, captures);
                String[] paths = Arrays.stream(captures).filter(path -> !CaptureRecovery.isRaw(path))
                        .toArray(String[]::new);
                if (isCurrent(ticket)) {
                    Arrays.sort(paths);
                    if (!reviewLatest(ticket, camera, paths, reportedFailures, destination)) {
                        result = paths.length == 0 ? "Print/PTP · no JPEGs found on the card"
                                : "Print/PTP · could not open JPEG · see diagnostics";
                    } else if (refresh) {
                        result = "Card photo available on the dashboard";
                    }
                }
            } catch (IOException e) {
                postLog(ticket, e.getMessage());
                result = "Print/PTP · card read failed · see diagnostics";
            }
            if (refresh) {
                readCameraTelemetry(ticket, camera, false);
            }
            String finalStatus = result;
            post(ticket, () -> {
                if (refresh) {
                    finishDashboardRefresh(finalStatus);
                } else {
                    updateStatus(finalStatus);
                    reviewButton.setEnabled(true);
                }
            });
        }
    }

    private void watch(int ticket, CameraSession camera, RemoteReconnect reconnect) throws IOException {
        String[] baseline = camera.scanCaptures();
        updateRawPaths(ticket, baseline);
        Set<String> seen = new HashSet<>(Arrays.asList(baseline));
        Set<String> reportedFailures = new HashSet<>();
        postLog(ticket, "Storage listing succeeded · " + seen.size() + " existing JPEG and CR2 files");
        readCameraTelemetry(ticket, camera, true);
        boolean recoveredPhoto = reconnect != null
                && recoverRemotePhoto(ticket, camera, baseline, reconnect, seen, reportedFailures);
        post(ticket, () -> {
            reviewButton.setEnabled(true);
            reviewButton.setVisibility(View.VISIBLE);
            cameraGallery.setConnected();
            remoteShutterButton.setEnabled(true);
            remoteShutterButton.setVisibility(View.VISIBLE);
            monitorButton.setEnabled(true);
            monitorButton.setVisibility(View.VISIBLE);
            showCaptureReady();
            monitorStatus.setText("Press the camera shutter\nTap for controls");
            if (reconnect != null) {
                finishRemoteShutter(recoveredPhoto ? "Camera reconnected · photo recovered"
                        : "Camera reconnected · no new preview found");
            }
        });

        CaptureRecovery recovery = new CaptureRecovery();
        CaptureInfo recoveryLocation = null;
        int eventErrors = 0;
        boolean waitForEvents = true;
        boolean hasPreviewed = recoveredPhoto;
        while (isCurrent(ticket)) {
            if (shouldCloseForLanguage() && !recovery.isPending()) return;
            if (waitForEvents) {
                try {
                    String path = camera.waitForPhotoEvent(recovery.eventWait(SystemClock.elapsedRealtime(), EVENT_WAIT_MS));
                    eventErrors = 0;
                    if (path != null && isCurrent(ticket)) {
                        CaptureInfo fix = captureInfo();
                        if (path.isEmpty()) {
                            if (!recovery.isPending()) {
                                recoveryLocation = fix;
                            }
                            recovery.request(SystemClock.elapsedRealtime(), path);
                        } else if (CaptureRecovery.isRaw(path)) {
                            post(ticket, () -> {
                                rawPathsByStem.put(CaptureRecovery.stem(path), path);
                                updateSaveButton();
                            });
                            if (!seen.contains(path) && !CaptureRecovery.hasJpegCompanion(path, seen)) {
                                if (!recovery.isPending()) {
                                    recoveryLocation = fix;
                                }
                                recovery.request(SystemClock.elapsedRealtime(), path);
                            }
                        } else if (!seen.contains(path)) {
                            if (tryPreview(ticket, camera, path, reportedFailures, PreviewDestination.VIEWER, fix)) {
                                seen.add(path);
                                recovery.receivedJpeg(path);
                                hasPreviewed = true;
                            } else {
                                if (!recovery.isPending()) {
                                    recoveryLocation = fix;
                                }
                                recovery.request(SystemClock.elapsedRealtime(), path);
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
                                Toast.makeText(this, AppText.ui(this, message), Toast.LENGTH_LONG).show();
                            }
                        });
                    } else {
                        SystemClock.sleep(EVENT_WAIT_MS);
                    }
                }
            } else if (reviewRequested.get() == null) {
                SystemClock.sleep(EVENT_WAIT_MS);
            }

            if (!isCurrent(ticket)) {
                return;
            }
            serviceGalleryRequest(ticket, camera, reportedFailures);
            if (!isCurrent(ticket)) {
                return;
            }
            ReviewAction action = reviewRequested.getAndSet(null);
            boolean manual = action != null;
            boolean refresh = action == ReviewAction.REFRESH_DASHBOARD;
            PreviewDestination destination = refresh ? PreviewDestination.DASHBOARD : PreviewDestination.VIEWER;
            if (!manual && !recovery.isDue(SystemClock.elapsedRealtime())) {
                continue;
            }
            boolean remote = action == ReviewAction.REMOTE_SHUTTER;
            CaptureInfo remoteLocation = remote ? captureInfo() : null;
            String capturedPath = null;
            boolean shutterFailed = false;
            if (remote) {
                try {
                    capturedPath = camera.captureToCard();
                    postLog(ticket, capturedPath.isEmpty() ? "Remote shutter completed · looking for the file"
                            : "Remote shutter reported " + capturedPath);
                } catch (IOException e) {
                    if (e.getMessage() != null && e.getMessage().contains("Remote shutter cleanup failed")) {
                        postLog(ticket, e.getMessage());
                        throw new RemoteReconnect(e, seen, remoteLocation);
                    }
                    shutterFailed = true;
                    postLog(ticket, e.getMessage());
                }
                if (!isCurrent(ticket)) {
                    return;
                }
            }
            boolean foundNew = false;
            boolean failedPreview = false;
            boolean scanFailed = false;
            try {
                if (!manual) {
                    postLog(ticket, "Checking CF card to recover an unresolved capture");
                }
                String[] paths = camera.scanCaptures();
                updateRawPaths(ticket, paths);
                Arrays.sort(paths);
                List<String> candidates = CaptureRecovery.candidates(paths, seen);
                if (remote && capturedPath != null && !capturedPath.isEmpty()
                        && Collections.binarySearch(Arrays.asList(paths), capturedPath) < 0
                        && !seen.contains(capturedPath)
                        && (!CaptureRecovery.isRaw(capturedPath)
                            || !CaptureRecovery.hasJpegCompanion(capturedPath, new HashSet<>(Arrays.asList(paths))))) {
                    candidates.add(capturedPath);
                }
                for (String path : candidates) {
                    if (!isCurrent(ticket)) {
                        return;
                    }
                    CaptureInfo capture = remote ? remoteLocation : manual ? null : recoveryLocation;
                    boolean identifiedCapture = candidates.size() == 1
                            || (capturedPath != null && CaptureRecovery.stem(path).equals(CaptureRecovery.stem(capturedPath)));
                    if (capture != null && !identifiedCapture) {
                        capture = new CaptureInfo(capture.location, null);
                    }
                    if (tryPreview(ticket, camera, path, reportedFailures, destination, capture)) {
                        seen.add(path);
                        if (!CaptureRecovery.isRaw(path)) {
                            recovery.receivedJpeg(path);
                        }
                        hasPreviewed = true;
                        foundNew = true;
                    } else {
                        failedPreview = true;
                    }
                }
                if (manual && !waitForEvents && isCurrent(ticket)) {
                    eventErrors = 0;
                    waitForEvents = true;
                    post(ticket, () -> {
                        showCaptureReady();
                        monitorStatus.setText("Press the camera shutter\nTap for controls");
                    });
                }
                if (action == ReviewAction.CHECK_CARD && !foundNew && isCurrent(ticket)) {
                    if (hasPreviewed) {
                        post(ticket, this::openDashboardPhoto);
                    } else if (paths.length > 0) {
                        List<String> available = CaptureRecovery.candidates(paths, Collections.emptySet());
                        String latest = available.get(available.size() - 1);
                        reportedFailures.remove(latest);
                        hasPreviewed = tryPreview(ticket, camera, latest, reportedFailures);
                    }
                }
            } catch (IOException e) {
                scanFailed = true;
                postLog(ticket, e.getMessage());
            }
            if (refresh) {
                readCameraTelemetry(ticket, camera, true);
                String result = scanFailed || failedPreview ? "Some photos could not be read · see diagnostics"
                        : foundNew ? "Latest capture updated" : null;
                post(ticket, () -> finishDashboardRefresh(result));
            }
            if (remote) {
                String result = foundNew ? (shutterFailed ? "New photo found after remote shutter error"
                        : "Remote shutter complete")
                        : shutterFailed ? "Remote shutter failed · see diagnostics"
                        : "Remote shutter returned · use Check card to find the photo";
                post(ticket, () -> finishRemoteShutter(result));
            }
            boolean retry = !foundNew || failedPreview;
            if (!manual && retry && recovery.isLastCheck()) {
                postLog(ticket, "Capture recovery finished · no further preview became available");
            }
            // A manual scan can also satisfy an already pending recovery.
            if (!manual || foundNew) {
                recovery.completeCheck(SystemClock.elapsedRealtime(), !manual && retry);
            }
        }
    }

    private boolean recoverRemotePhoto(int ticket, CameraSession camera, String[] cardFiles,
                                       RemoteReconnect reconnect, Set<String> seen, Set<String> failures) {
        Arrays.sort(cardFiles);
        List<String> candidates = CaptureRecovery.candidates(cardFiles, reconnect.previousFiles);
        postLog(ticket, "Remote shutter reconnect · " + candidates.size() + " new capture candidates");
        boolean recovered = false;
        for (String path : candidates) {
            if (!isCurrent(ticket)) {
                return recovered;
            }
            CaptureInfo fix = candidates.size() == 1 ? reconnect.captureLocation : null;
            if (tryPreview(ticket, camera, path, failures, PreviewDestination.VIEWER, fix)) {
                recovered = true;
            } else {
                seen.remove(path);
            }
        }
        return recovered;
    }

    private void readCameraTelemetry(int ticket, CameraSession camera, boolean legacyCanon) {
        if (isCurrent(ticket)) {
            long[] data = camera.telemetry(legacyCanon);
            post(ticket, () -> renderCameraTelemetry(data));
        }
    }

    private void renderCameraTelemetry(long[] data) {
        boolean hasSpace = data != null && data[0] > 0 && data[1] >= 0 && data[1] <= data[0];
        cameraCardSpace.setVisibility(hasSpace ? View.VISIBLE : View.GONE);
        if (hasSpace) {
            cameraCardSpace.setText(String.format(Locale.getDefault(), "CF card · %s free of %s",
                    Formatter.formatShortFileSize(this, data[1]), Formatter.formatShortFileSize(this, data[0])));
        }
        int battery = data == null ? 0 : (int) data[2];
        String batteryText;
        switch (battery) {
            case 1: batteryText = "Camera battery · OK"; break;
            case 2: batteryText = "Camera battery · Low"; break;
            case 3: batteryText = "Camera power · AC adapter"; break;
            default: batteryText = null;
        }
        cameraBattery.setText(batteryText);
        cameraBattery.setTextColor(battery == 2 ? RED : MUTED);
        cameraBattery.setVisibility(batteryText == null ? View.GONE : View.VISIBLE);
    }

    private boolean reviewLatest(int ticket, CameraSession camera, String[] sortedPaths, Set<String> failures,
                                 PreviewDestination destination) {
        if (sortedPaths.length == 0) {
            postLog(ticket, "No JPEGs found in DCIM");
            return false;
        }
        String path = sortedPaths[sortedPaths.length - 1];
        failures.remove(path);
        return tryPreview(ticket, camera, path, failures, destination, null);
    }

    private void showGallery() {
        updateNavigation("Gallery");
        cancelPhotoOpen();
        gridOpen = true;
        fullscreen.setVisibility(View.GONE);
        dashboard.setVisibility(View.GONE);
        cameraGallery.setVisibility(View.VISIBLE);
        cameraGallery.requestFocus();
        restoreSystemBars();
        cameraGallery.scheduleVisibleFiles();
    }

    private void showDashboard() {
        updateNavigation("Capture");
        cancelPhotoOpen();
        gridOpen = false;
        cardReviewPath = null;
        cameraGallery.pauseThumbnails();
        fullscreen.setVisibility(View.GONE);
        cameraGallery.setVisibility(View.GONE);
        dashboard.setVisibility(View.VISIBLE);
        restoreSystemBars();
    }

    private void cancelPhotoOpen() {
        cardOpenRequested = false;
        if (loadingPhoto != null) {
            loadingPhotoSuperseded = true;
        }
    }

    private void selectGalleryPhoto(String key) {
        filteredReview = true;
        openGalleryPhoto(key);
    }

    private void openGalleryPhoto(String key) {
        if (loadingPhoto != null || cardOpenRequested) {
            return;
        }
        PreviewPhoto cached = recentEntries.get(key);
        boolean onCard = cameraGallery.contains(key);
        if (cached != null) {
            cameraGallery.pauseThumbnails();
            openPhoto(cached, true, onCard ? key : null);
        } else if (onCard && selectedDevice != null && cameraGallery.canRequest()) {
            cameraGallery.pauseThumbnails();
            cardOpenRequested = true;
            requestGallery(GalleryAction.OPEN, key);
        }
    }

    private Bitmap galleryThumbnail(String key) {
        PreviewPhoto cached = recentEntries.get(key);
        return cached != null && cached.thumbnail != null ? cached.thumbnail : cardThumbnails.get(key);
    }

    private void queueVisibleThumbnails(List<String> paths) {
        List<String> needed = new ArrayList<>();
        if (cameraGallery != null && cameraGallery.isShown() && cameraGallery.canRequest()) {
            for (String path : paths) {
                // Unopened RAW tiles stay labeled; do not download whole CR2s for grid thumbnails.
                if (!CaptureRecovery.isRaw(path) && !path.equals(thumbnailInFlight.get()) && galleryThumbnail(path) == null
                        && !failedThumbnails.contains(path)) {
                    needed.add(path);
                }
            }
        }
        thumbnailRequests.set(needed);
    }

    private void requestGallery(GalleryAction action, String path) {
        if (languageRestartPending || selectedDevice == null || !cameraGallery.canRequest()) {
            return;
        }
        String message;
        switch (action) {
            case OPEN:
                message = "Opening JPEG from the card…";
                break;
            case DELETE:
                message = "Deleting JPEG from the card…";
                break;
            default:
                message = "Reading the CF card…";
                failedThumbnails.clear();
                cardThumbnails.evictAll();
                break;
        }
        cameraGallery.showBusy(message);
        log(message);
        galleryRequest.set(new GalleryRequest(action, path));
        updateHistoryControls();
    }

    private void serviceGalleryRequest(int ticket, CameraSession camera, Set<String> failures) {
        GalleryRequest request = galleryRequest.getAndSet(null);
        if (!isCurrent(ticket)) {
            return;
        }
        if (request == null) {
            RawSaveRequest raw = rawSaveRequest.getAndSet(null);
            BatchCopy batch = batchCopy.get();
            BatchDelete deletion=batchDelete.get();
            if (raw != null) {
                fetchRawForSave(ticket, camera, raw);
            } else if (batch != null) {
                copyNextPhoto(ticket, camera, batch);
            } else if(deletion!=null) {
                deleteNextPhoto(ticket,camera,deletion);
            } else {
                serviceThumbnail(ticket, camera);
            }
            return;
        }
        if (request.action == GalleryAction.OPEN) {
            failures.remove(request.path);
            boolean opened = tryPreview(ticket, camera, request.path, failures, PreviewDestination.GALLERY, null);
            post(ticket, () -> {
                cardOpenRequested = false;
                finishGalleryRequest(opened ? null : "Could not open JPEG · see diagnostics");
            });
        } else if (request.action == GalleryAction.DELETE) {
            try {
                camera.deleteCameraFile(request.path);
                failures.remove(request.path);
                post(ticket, () -> cardPhotoDeleted(request.path));
            } catch (IOException e) {
                postLog(ticket, e.getMessage());
                post(ticket, () -> finishGalleryRequest("Could not delete camera file · see diagnostics"));
            }
        } else {
            try {
                String[] captures = camera.scanCaptures();
                updateRawPaths(ticket, captures);
                String[] paths = captures;
                Arrays.sort(paths, Collections.reverseOrder());
                post(ticket, () -> {
                    cameraGallery.showPaths(paths);
                    updateHistoryControls();
                });
            } catch (IOException e) {
                postLog(ticket, e.getMessage());
                post(ticket, () -> finishGalleryRequest("Could not read the camera gallery · see diagnostics"));
            }
        }
    }

    private void requestBatchCopy(List<String> selected) {
        if (languageRestartPending || selectedDevice == null || !cameraGallery.canRequest() || batchCopy.get() != null || batchDelete.get()!=null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 29) {
            startBatchCopy(selected, null);
        } else {
            try {
                pendingCopyPaths = new ArrayList<>(selected);
                pendingCopyGeneration = generation;
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), COPY_PHOTO_FOLDER);
            } catch (ActivityNotFoundException e) {
                pendingCopyPaths = Collections.emptyList();
                Toast.makeText(this, AppText.ui(this, "No folder picker is available"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void startBatchCopy(List<String> selected, Uri folder) {
        if (languageRestartPending || selectedDevice == null || !cameraGallery.canRequest()) {
            return;
        }
        List<String> paths = new ArrayList<>();
        for (String path : selected) {
            if (cameraGallery.contains(path) && !CaptureRecovery.isRaw(path)) {
                paths.add(path);
            }
        }
        if (!paths.isEmpty() && batchCopy.compareAndSet(null, new BatchCopy(generation, paths, folder, photographerProfile))) {
            cameraGallery.showCopyProgress("Copying " + paths.size() + " photos…");
        }
    }

    private void stopBatchCopy() {
        BatchDelete deletion=batchDelete.get();
        if(deletion!=null) {
            deletion.stopping=true;
            cameraGallery.showCopyProgress("Stopping after the current operation…");
        }
        BatchCopy batch = batchCopy.get();
        if (batch != null) {
            batch.stopping = true;
            cameraGallery.showCopyProgress("Stopping after the current transfer…");
        }
    }

    private void copyNextPhoto(int ticket, CameraSession camera, BatchCopy batch) {
        if (batch.cameraSession != ticket || !isCurrent(ticket)) {
            return;
        }
        if (!batch.stopping && batch.completed < batch.paths.size()) {
            String path = batch.paths.get(batch.completed);
            File temporary = null;
            File authored = null;
            try {
                temporary = File.createTempFile("batch-copy-", ".jpg", getCacheDir());
                camera.download(path, temporary);
                if (!isCurrent(ticket)) {
                    return;
                }
                if (temporary.length() == 0 || temporary.length() > MAX_JPEG_BYTES) {
                    throw new IOException("JPEG size outside transfer limit");
                }
                String filename = path.substring(path.lastIndexOf('/') + 1);
                File source = temporary;
                if (batch.photographer != null) {
                    authored = File.createTempFile("batch-photographer-", ".jpg", getCacheDir());
                    batch.photographer.writeCopy(temporary, authored, getCacheDir());
                    source = authored;
                }
                if (batch.folder == null) {
                    PhotoStorage.saveToGallery(getContentResolver(), source, filename);
                } else {
                    PhotoStorage.saveJpegToFolder(getContentResolver(), source, filename, batch.folder);
                }
                batch.copied++;
            } catch (IOException | RuntimeException e) {
                postLog(ticket, "Could not copy " + path + ": " + e.getMessage());
            } finally {
                deletePreviewFile(temporary);
                deletePreviewFile(authored);
            }
            batch.completed++;
        }

        int total = batch.paths.size();
        if (batch.stopping || batch.completed == total) {
            String result = batch.copied + " of " + total + " photos copied";
            if (batch.stopping) {
                result += " · Stopped";
            }
            String message = result;
            post(ticket, () -> {
                if (batchCopy.compareAndSet(batch, null)) {
                    cameraGallery.finishCopy(message);
                    log(message);
                    Toast.makeText(this, AppText.ui(this, message), Toast.LENGTH_SHORT).show();
                }
            });
        } else {
            String progress = "Processed " + batch.completed + " of " + total + " photos…";
            post(ticket, () -> {
                if (batchCopy.get() == batch && !batch.stopping) {
                    cameraGallery.showCopyProgress(progress);
                }
            });
        }
    }

    private void updateRawPaths(int ticket, String[] captures) {
        Map<String, String> paths = new HashMap<>();
        for (String path : captures) {
            if (CaptureRecovery.isRaw(path)) {
                paths.put(CaptureRecovery.stem(path), path);
            }
        }
        post(ticket, () -> {
            rawPathsByStem.clear();
            rawPathsByStem.putAll(paths);
            updateSaveButton();
        });
    }

    private void fetchRawForSave(int ticket, CameraSession camera, RawSaveRequest request) {
        File raw = null;
        try {
            raw = File.createTempFile("raw-save-", ".cr2", getCacheDir());
            camera.download(request.path, raw);
            validateRawSize(raw);
            File downloaded = raw;
            if (main.post(() -> {
                if (isCurrent(ticket) && waitingForRaw && savingPhoto == request.photo) {
                    request.photo.rawFile = downloaded;
                    request.photo.rawName = request.path.substring(request.path.lastIndexOf('/') + 1);
                    waitingForRaw = false;
                    choosePhotoDestination();
                } else {
                    downloaded.delete();
                }
            })) {
                raw = null;
            }
        } catch (IOException e) {
            postLog(ticket, "Could not download " + request.path + ": " + e.getMessage());
            post(ticket, () -> {
                if (waitingForRaw && savingPhoto == request.photo) {
                    finishPhotoSave(request.photo, false, "Could not download the original RAW");
                }
            });
        } finally {
            if (raw != null) {
                raw.delete();
            }
        }
    }

    private void serviceThumbnail(int ticket, CameraSession camera) {
        List<String> batch = thumbnailRequests.getAndSet(Collections.emptyList());
        if (batch.isEmpty()) {
            return;
        }
        String path = batch.get(0);
        thumbnailInFlight.set(path);
        Bitmap bitmap = null;
        File file = null;
        try {
            file = File.createTempFile("card-thumbnail-", ".jpg", getCacheDir());
            if (!cameraThumbnailUnsupported) {
                try {
                    camera.downloadJpegThumbnail(path, file);
                    bitmap = decodeGalleryThumbnail(file);
                } catch (IOException e) {
                    cameraThumbnailUnsupported = e.getMessage() != null && e.getMessage().contains("(-6)");
                }
            }
            if (bitmap == null && isCurrent(ticket) && gridOpen && galleryRequest.get() == null) {
                camera.download(path, file);
                bitmap = decodeGalleryThumbnail(file);
            }
        } catch (IOException | RuntimeException ignored) {
            // The file tile remains usable even without a thumbnail.
        } finally {
            if (file != null && !file.delete()) {
                postLog(ticket, "Could not remove temporary gallery thumbnail");
            }
        }
        Bitmap result = bitmap;
        post(ticket, () -> {
            thumbnailInFlight.compareAndSet(path, null);
            if (cameraGallery.contains(path)) {
                if (result != null) {
                    cardThumbnails.put(path, result);
                } else if (gridOpen && galleryRequest.get() == null && cameraGallery.canRequest()) {
                    failedThumbnails.add(path);
                    log("Gallery thumbnail unavailable for " + path + " · tap the file to try opening it");
                }
                cameraGallery.refreshThumbnails();
                cameraGallery.scheduleVisibleFiles();
            }
        });
    }

    private Bitmap decodeGalleryThumbnail(File file) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            return null;
        }
        options.inJustDecodeBounds = false;
        options.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(options.outWidth, options.outHeight) / 180));
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }

    private void finishGalleryRequest(String error) {
        cameraGallery.finishRequest(error);
        updateHistoryControls();
        if (error != null) {
            log(error);
            Toast.makeText(this, AppText.ui(this, error), Toast.LENGTH_SHORT).show();
        }
    }

    private String deletableCameraPath() {
        PreviewPhoto photo = displayedPhoto;
        if (selectedDevice == null || photo == null || photo.cameraSession != generation
                || photo.cameraPath == null) {
            return null;
        }
        String name = photo.cameraPath.toLowerCase(Locale.ROOT);
        return name.endsWith(".jpg") || name.endsWith(".jpeg") || CaptureRecovery.isRaw(name)
                ? photo.cameraPath : null;
    }

    private void confirmBatchDelete(List<String> selected) {
        if(languageRestartPending || selectedDevice==null || !cameraGallery.canRequest()
                || batchCopy.get()!=null || batchDelete.get()!=null) return;
        List<String> paths=new ArrayList<>();
        for(String path:new java.util.LinkedHashSet<>(selected)) {
            String name=path.toLowerCase(Locale.ROOT);
            if(cameraGallery.contains(path) && path.startsWith("/")
                    && (name.endsWith(".jpg") || name.endsWith(".jpeg") || CaptureRecovery.isRaw(path))) paths.add(path);
        }
        if(paths.isEmpty()) return;
        int ticket=generation;
        new InterfaceDialog(this).setTitle("Delete selected files?")
                .setMessage(AppText.ui(this,"Selected files")+": "+paths.size()+"\n\n"
                        +AppText.ui(this,"Permanently delete these files from the camera CF card? Phone copies will be kept. A RAW+JPEG pair is deleted only if both files are selected.")
                        +"\n\n"+String.join("\n",paths))
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Delete selected",(dialog,which)-> {
                    if(!isCurrent(ticket) || languageRestartPending || selectedDevice==null || !cameraGallery.canRequest()
                            || batchCopy.get()!=null) return;
                    if(batchDelete.compareAndSet(null,new BatchDelete(ticket,paths))) {
                        cameraGallery.pauseThumbnails();
                        cameraGallery.showCopyProgress("Deleting selected files…");
                        updateHistoryControls();
                    }
                }).show();
    }

    private void deleteNextPhoto(int ticket,CameraSession camera,BatchDelete batch) {
        if(batch.ticket!=ticket || !isCurrent(ticket) || batch.finishing) return;
        if(!batch.stopping && batch.processed<batch.paths.size()) {
            String path=batch.paths.get(batch.processed);
            try {
                camera.deleteCameraFile(path);
                batch.deleted++;
                post(ticket,()->cardPhotoDeleted(path,true));
            } catch(IOException failure) {
                batch.failed++;
                postLog(ticket,"Could not delete "+path+": "+failure.getMessage());
                String message=String.valueOf(failure.getMessage());
                if(message.contains("(-52)") || message.contains("No such device")) {
                    batch.stopping=true;
                    batch.finishing=true;
                    post(ticket,()->finishSession("Camera disconnected during deletion"));
                    return;
                }
            }
            batch.processed++;
        }
        if(batch.stopping || batch.processed==batch.paths.size()) {
            batch.finishing=true;
            String[] remaining=null;
            try { remaining=camera.scanCaptures();updateRawPaths(ticket,remaining); }
            catch(IOException failure) { postLog(ticket,"Could not refresh card after deletion: "+failure.getMessage()); }
            String[] refreshed=remaining;
            String result=String.format(Locale.ROOT,"Deleted: %d · Failed: %d · Not processed: %d",
                    batch.deleted,batch.failed,batch.paths.size()-batch.processed);
            post(ticket,()-> {
                if(batchDelete.compareAndSet(batch,null)) {
                    if(refreshed!=null) cameraGallery.showPaths(refreshed);
                    cameraGallery.finishCopy(result);
                    updateHistoryControls();
                    log(result);
                    Toast.makeText(this,AppText.ui(this,result),Toast.LENGTH_LONG).show();
                    maybeRestartForLanguage();
                }
            });
        } else {
            String progress="Deleting selected files… · "+batch.processed+" / "+batch.paths.size();
            post(ticket,()-> { if(batchDelete.get()==batch) cameraGallery.showCopyProgress(progress); });
        }
    }

    private void confirmCardDelete() {
        String path = deletableCameraPath();
        if (path == null || !cameraGallery.canRequest() || loadingPhoto != null || cardOpenRequested) {
            return;
        }
        PreviewPhoto photo = displayedPhoto;
        int ticket = generation;
        String format = CaptureRecovery.isRaw(path) ? "RAW (CR2)" : "JPEG";
        new InterfaceDialog(this)
                .setTitle("Delete from camera?")
                .setMessage("Permanently delete this " + format + " file from the CF card?\n\n" + path
                        + "\n\nOnly this file will be deleted. Any saved copy on your phone stays there.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete " + format, (dialog, which) -> {
                    if (isCurrent(ticket) && displayedPhoto == photo && fullscreen.isShown()
                            && path.equals(deletableCameraPath())) {
                        requestGallery(GalleryAction.DELETE, path);
                    }
                })
                .show();
    }

    private void cardPhotoDeleted(String path) { cardPhotoDeleted(path,false); }

    private void cardPhotoDeleted(String path,boolean batch) {
        int index = cameraGallery.reviewOrder(filteredReview).indexOf(path);
        cameraGallery.removeFile(path);
        if (CaptureRecovery.isRaw(path)) {
            rawPathsByStem.remove(CaptureRecovery.stem(path));
        }
        cardThumbnails.remove(path);
        failedThumbnails.remove(path);
        PreviewPhoto previousCapture = latestCapture;
        if (isMatchingCardPhoto(latestCapture, path)) {
            latestCapture = null;
        }
        PreviewPhoto previousDisplay = displayedPhoto;
        boolean deletedDisplayedPhoto = isMatchingCardPhoto(previousDisplay, path);
        if (deletedDisplayedPhoto) {
            setDisplayedPhoto(null);
            preview.setImageDrawable(null);
            renderExposure(monitorExposure, Collections.emptyList());
            updateZoomButton();
        }
        for (int i = recentPhotos.size() - 1; i >= 0; i--) {
            if (isMatchingCardPhoto(recentPhotos.get(i), path)) {
                PreviewPhoto removed = recentPhotos.remove(i);
                if (removed == previousCapture) {
                    previousCapture = null;
                }
                if (removed == previousDisplay) {
                    previousDisplay = null;
                }
                discardPhoto(removed);
            }
        }
        if (isMatchingCardPhoto(previousCapture, path)) {
            discardPhoto(previousCapture);
        }
        if (previousDisplay != previousCapture && isMatchingCardPhoto(previousDisplay, path)) {
            discardPhoto(previousDisplay);
        }
        PreviewPhoto remaining = dashboardCapture();
        if (remaining == null) {
            dashboardPhoto.setImageDrawable(null);
            dashboardPhoto.setVisibility(View.GONE);
            dashboardInfoButton.setVisibility(View.GONE);
            monitorButton.setVisibility(View.GONE);
            photoShootingMode.setVisibility(View.GONE);
            photoTitle.setText("Latest capture");
            emptyPhoto.setVisibility(View.VISIBLE);
            renderExposure(photoExposure, Collections.emptyList());
        } else {
            renderLatestCapture(remaining);
        }
        updateRecentGallery();
        if(!batch) finishGalleryRequest(null);
        log("Deleted camera file from card: " + path);
        if(!batch) Toast.makeText(this, AppText.ui(this, "File deleted from CF card"), Toast.LENGTH_SHORT).show();
        if (deletedDisplayedPhoto) {
            cardReviewPath = null;
        }
        if (!batch && deletedDisplayedPhoto && fullscreen.isShown()) {
            showGallery();
            List<String> remainingOrder = cameraGallery.reviewOrder(filteredReview);
            if (!remainingOrder.isEmpty()) {
                openGalleryPhoto(remainingOrder.get(Math.max(0, Math.min(index, remainingOrder.size() - 1))));
            }
        }
    }

    private boolean isMatchingCardPhoto(PreviewPhoto photo, String path) {
        return photo != null && photo.cameraSession == generation && path.equals(photo.cameraPath);
    }

    private boolean tryPreview(int ticket, CameraSession camera, String path, Set<String> failures) {
        return tryPreview(ticket, camera, path, failures, PreviewDestination.VIEWER, null);
    }

    private boolean tryPreview(int ticket, CameraSession camera, String path, Set<String> failures,
                               PreviewDestination destination, CaptureInfo fix) {
        try {
            showPhoto(ticket, camera, path, destination, fix);
            failures.remove(path);
            return true;
        } catch (IOException e) {
            if (failures.add(path)) {
                postLog(ticket, "JPEG " + path + ": " + e.getMessage());
            }
            return false;
        }
    }

    private void showPhoto(int ticket, CameraSession camera, String path, PreviewDestination destination,
                           CaptureInfo fix) throws IOException {
        long started = SystemClock.elapsedRealtime();
        File temporary = File.createTempFile("photo-", ".jpg", getCacheDir());
        long bytes;
        boolean queued = false;
        String filename = path.substring(path.lastIndexOf('/') + 1);
        PreviewPhoto photo = new PreviewPhoto(temporary, filename);
        try {
            photo.cameraPath = path;
            photo.cameraSession = ticket;
            photo.rawPreview = CaptureRecovery.isRaw(path);
            if (photo.rawPreview) {
                photo.metadata = downloadRawPreview(ticket, camera, photo);
            } else {
                camera.download(path, temporary);
                photo.metadata = readPhotoMetadata(ticket, temporary, filename);
            }
            bytes = temporary.length();
            if (bytes == 0 || bytes > MAX_JPEG_BYTES) {
                throw new IOException("JPEG size outside preview limit");
            }
            DecodedPreview decoded = decodeJpeg(photo);
            if (decoded.bitmap == null) {
                throw new IOException("Android could not decode the JPEG");
            }
            if (!isCurrent(ticket)) {
                return;
            }
            if (decoded.fullResolution) {
                photo.width = decoded.bitmap.getWidth();
                photo.height = decoded.bitmap.getHeight();
            }
            prepareThumbnail(photo);
            queued = main.post(() -> {
                if (!isCurrent(ticket) || (destination == PreviewDestination.GALLERY && !cardOpenRequested)) {
                    discardPhoto(photo);
                    return;
                }
                if (fix != null) {
                    photo.conditions = fix.conditions;
                    if (fix.location != null && (geotaggingEnabled || conditionsEnabled)
                            && captureLocation.hasPermission()) {
                        photo.location = fix.location;
                        photo.address = captureLocation.lookUpAddress(fix.location);
                    }
                }
                addRecentPhoto(photo, decoded, destination);
                String result = photo.rawPreview ? "RAW embedded preview"
                        : displayedPhoto == photo ? "Preview" : "Cached";
                log(String.format(Locale.US, "%s %s · %,d bytes · %d × %d · %,d ms to process",
                        result, filename, bytes, decoded.bitmap.getWidth(), decoded.bitmap.getHeight(),
                        SystemClock.elapsedRealtime() - started));
            });
        } finally {
            if (!queued) {
                deletePreviewFile(photo.file);
                deletePreviewFile(photo.rawFile);
            }
        }
    }

    private PhotoMetadata readPhotoMetadata(int ticket, File file, String name) {
        try {
            return PhotoMetadata.read(file);
        } catch (IOException | RuntimeException e) {
            postLog(ticket, "Could not read EXIF for " + name);
            return PhotoMetadata.EMPTY;
        }
    }

    private PhotoMetadata downloadRawPreview(int ticket, CameraSession camera, PreviewPhoto photo)
            throws IOException {
        if (!isCurrent(ticket)) {
            throw new IOException("Camera disconnected");
        }
        postLog(ticket, "Downloading " + photo.name + " for its embedded JPEG and RAW metadata");
        File raw = File.createTempFile("raw-preview-", ".cr2", getCacheDir());
        try {
            camera.download(photo.cameraPath, raw);
            validateRawSize(raw);
            PhotoMetadata metadata = readPhotoMetadata(ticket, raw, photo.name);
            RawPreview.extract(raw, photo.file);
            photo.rawFile = raw;
            photo.rawName = photo.name;
            return metadata;
        } finally {
            if (photo.rawFile == null && !raw.delete()) {
                postLog(ticket, "Could not remove temporary RAW file");
            }
        }
    }

    private static void validateRawSize(File file) throws IOException {
        if (file.length() == 0 || file.length() > MAX_JPEG_BYTES) {
            throw new IOException("RAW file size outside transfer limit");
        }
    }

    private void prepareThumbnail(PreviewPhoto photo) {
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                photo.thumbnail = ImageDecoder.decodeBitmap(ImageDecoder.createSource(photo.file),
                        (decoder, info, source) -> {
                            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
                            int width = info.getSize().getWidth();
                            int height = info.getSize().getHeight();
                            float scale = Math.min(1f, 480f / Math.max(width, height));
                            decoder.setTargetSize(Math.max(1, Math.round(width * scale)),
                                    Math.max(1, Math.round(height * scale)));
                        });
            } else {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(photo.file.getAbsolutePath(), options);
                options.inJustDecodeBounds = false;
                options.inSampleSize = Math.max(1, Integer.highestOneBit(
                        Math.max(options.outWidth, options.outHeight) / 480));
                photo.thumbnail = orientBitmap(BitmapFactory.decodeFile(photo.file.getAbsolutePath(), options),
                        photo.metadata);
            }
            if (photo.thumbnail != null) {
                int width = photo.thumbnail.getWidth();
                int height = photo.thumbnail.getHeight();
                int[] pixels = new int[width * height];
                photo.thumbnail.getPixels(pixels, 0, width, 0, 0, width, height);
                photo.histogram = new PhotoHistogram(pixels);
            }
        } catch (IOException | RuntimeException ignored) {
            // A missing thumbnail or histogram must not prevent review of a valid full JPEG.
        }
    }

    private void addRecentPhoto(PreviewPhoto photo, DecodedPreview decoded, PreviewDestination destination) {
        boolean fromGallery = destination == PreviewDestination.GALLERY;
        boolean openViewer = fromGallery || (destination == PreviewDestination.VIEWER
                && (selectedTab.equals("Capture"))
                && cardReviewPath == null && !cardOpenRequested && !gridOpen
                && refreshProgress.getVisibility() != View.VISIBLE);
        photo.downloadedFromGallery = fromGallery;
        if (!fromGallery) {
            PreviewPhoto previous = latestCapture;
            latestCapture = photo;
            discardPhoto(previous);
        }
        recentPhotos.add(photo);
        if (recentPhotos.size() > RECENT_PHOTO_LIMIT) {
            discardPhoto(recentPhotos.remove(0));
        }
        monitorButton.setEnabled(true);
        monitorButton.setVisibility(View.VISIBLE);
        renderLatestCapture(dashboardCapture());
        updateRecentGallery();
        if (openViewer) {
            if (loadingPhoto != null) {
                loadingPhotoSuperseded = true;
            }
            if (!fromGallery) {
                filteredReview = false;
            }
            cardReviewPath = fromGallery && cameraGallery.contains(photo.cameraPath) ? photo.cameraPath : null;
            displayPhoto(photo, decoded);
            showFullscreen();
        } else {
            updateHistoryControls();
        }
        cameraGallery.refreshThumbnails();
    }

    private PreviewPhoto dashboardCapture() {
        return latestCapture != null ? latestCapture
                : recentPhotos.isEmpty() ? null : recentPhotos.get(recentPhotos.size() - 1);
    }

    private void openDashboardPhoto() {
        filteredReview = false;
        PreviewPhoto photo = dashboardCapture();
        if (photo == null) {
            showFullscreen();
        } else {
            openPhoto(photo, true);
        }
    }

    private void displayPhoto(PreviewPhoto photo, DecodedPreview decoded) {
        photo.actualPixelsAvailable = decoded.fullResolution;
        setDisplayedPhoto(photo);
        List<String> exposure = photo.metadata.exposure;
        if (photo.rawPreview) {
            exposure = new ArrayList<>(exposure);
            exposure.add(0, "RAW preview");
        }
        renderExposure(monitorExposure, exposure);
        preview.setPhoto(decoded.bitmap, photo.rawPreview);
        monitorStatus.setVisibility(View.GONE);
        updateZoomButton();
        updateHistoryControls();
    }

    private void setDisplayedPhoto(PreviewPhoto photo) {
        PreviewPhoto previous = displayedPhoto;
        displayedPhoto = photo;
        discardPhoto(previous);
        updateSaveButton();
    }

    private void discardPhoto(PreviewPhoto photo) {
        if (photo != null && photo != latestCapture && photo != displayedPhoto && photo != savingPhoto
                && photo != loadingPhoto && !recentPhotos.contains(photo)) {
            deletePreviewFile(photo.file);
            deletePreviewFile(photo.rawFile);
        }
    }

    private void deletePreviewFile(File file) {
        if (file != null && file.exists() && !file.delete() && !destroyed) {
            main.post(() -> log("Could not remove temporary preview"));
        }
    }

    private void updateZoomButton() {
        boolean available = displayedPhoto != null && displayedPhoto.actualPixelsAvailable;
        zoomButton.setVisibility(available ? View.VISIBLE : View.GONE);
        boolean fit = preview.isFit();
        String label = fit ? "100%" : "Fit";
        if (!label.contentEquals(zoomButton.getText())) {
            zoomButton.setText(label);

            reviewIcon(zoomButton, fit ? R.drawable.ic_review_zoom : R.drawable.ic_review_fit, WHITE);
        }
        zoomButton.setContentDescription(fit
                ? displayedPhoto != null && displayedPhoto.rawPreview
                    ? "Zoom embedded JPEG preview to actual pixels" : "Zoom to actual pixels"
                : "Fit photo to screen");
        infoButton.setVisibility(displayedPhoto != null ? View.VISIBLE : View.GONE);
        if (displayedPhoto != null) {
            monitorExposure.setVisibility(preview.isFit() && monitorExposure.getChildCount() > 0
                    ? View.VISIBLE : View.GONE);
        }
    }

    private void updateHistoryControls() {
        List<String> order = cameraGallery.reviewOrder(filteredReview);
        int index = displayedPhoto == null ? -1 : order.indexOf(galleryKey(displayedPhoto));
        int count = order.size();
        boolean canBrowse = loadingPhoto == null && !cardOpenRequested && displayedPhoto != null;
        boolean visible = displayedPhoto != null && monitorControlsVisible;
        boolean canDelete = deletableCameraPath() != null;
        monitorControls.setVisibility(visible ? View.VISIBLE : View.GONE);
        updateSaveButton();
        historyControls.setVisibility(visible ? View.VISIBLE : View.GONE);
        monitorGalleryButton.setVisibility(displayedPhoto != null ? View.VISIBLE : View.GONE);
        boolean cardPhoto = displayedPhoto != null && displayedPhoto.cameraPath != null
                && ((displayedPhoto.cameraPath.toLowerCase(Locale.ROOT).endsWith(".jpg") || displayedPhoto.cameraPath.toLowerCase(Locale.ROOT).endsWith(".jpeg")) || CaptureRecovery.isRaw(displayedPhoto.cameraPath));
        deleteButton.setVisibility(cardPhoto ? View.VISIBLE : View.GONE);
        String deleteHint = canDelete ? "Delete this file from the camera card"
                : selectedDevice == null ? "Reconnect the camera to delete this file"
                : "Open this photo again from the camera gallery to delete it";
        deleteButton.setContentDescription("Delete. " + deleteHint);
        deleteButton.setTooltipText(deleteHint);
        deleteButton.setEnabled(canDelete && canBrowse && cameraGallery.canRequest());
        olderButton.setVisibility(count > 1 ? View.VISIBLE : View.GONE);
        newerButton.setVisibility(count > 1 ? View.VISIBLE : View.GONE);
        olderButton.setEnabled(canBrowse && index >= 0 && index < count - 1);
        newerButton.setEnabled(canBrowse && index > 0);
        if (displayedPhoto != null) {
            String position = index < 0 ? "Older preview" : (index + 1) + " / " + count;
            photoPosition.setText(cardOpenRequested ? "Opening JPEG from the card…"
                    : displayedPhoto.name + "  ·  " + position);
        }
    }

    private void browsePhoto(int direction) {
        if (displayedPhoto == null || loadingPhoto != null || cardOpenRequested) {
            return;
        }
        List<String> order = cameraGallery.reviewOrder(filteredReview);
        int index = order.indexOf(galleryKey(displayedPhoto));
        int target = index - direction;
        if (index >= 0 && target >= 0 && target < order.size()) {
            openGalleryPhoto(order.get(target));
        }
    }

    private void openPhoto(PreviewPhoto photo, boolean fullscreenRequested) {
        openPhoto(photo, fullscreenRequested, null);
    }

    private void openPhoto(PreviewPhoto photo, boolean fullscreenRequested, String cardPath) {
        if (loadingPhoto != null) {
            return;
        }
        if (photo == displayedPhoto) {
            cardReviewPath = cardPath;
            updateHistoryControls();
            if (fullscreenRequested) {
                showFullscreen();
            }
            return;
        }
        loadingPhoto = photo;
        int ticket = generation;
        loadingPhotoSuperseded = false;
        updateHistoryControls();
        photoStorage.execute(() -> {
            DecodedPreview decoded = null;
            try {
                decoded = decodeJpeg(photo);
            } catch (IOException | RuntimeException ignored) {
                // Keep the current preview if Android cannot reopen the cached JPEG.
            }
            DecodedPreview result = decoded;
            main.post(() -> {
                loadingPhoto = null;
                boolean superseded = loadingPhotoSuperseded;
                loadingPhotoSuperseded = false;
                boolean validReview = cardPath == null || (isCurrent(ticket) && cameraGallery.contains(cardPath));
                if (!destroyed && !superseded && validReview && result != null && result.bitmap != null) {
                    cardReviewPath = cardPath;
                    displayPhoto(photo, result);
                    if (fullscreenRequested) {
                        showFullscreen();
                    }
                } else {
                    discardPhoto(photo);
                    if (!destroyed && !superseded && validReview) {
                        updateHistoryControls();
                        Toast.makeText(this, AppText.ui(this, "Could not open recent photo"), Toast.LENGTH_SHORT).show();
                    } else if (!destroyed) {
                        updateHistoryControls();
                    }
                }
            });
        });
    }

    private String rawCameraPath(PreviewPhoto photo) {
        if (photo == null || photo.cameraSession != generation || selectedDevice == null
                || photo.cameraPath == null) {
            return null;
        }
        return rawPathsByStem.get(CaptureRecovery.stem(photo.cameraPath));
    }

    private static boolean samePhotographer(PhotographerProfile first, PhotographerProfile second) {
        if (first == second) return true;
        return first != null && second != null && first.name.equals(second.name)
                && first.copyright.equals(second.copyright) && first.email.equals(second.email)
                && first.phone.equals(second.phone) && first.website.equals(second.website);
    }

    private boolean jpegSavedWithCurrentAttribution(PreviewPhoto photo) {
        return photo.saved && (!photo.jpegExported || samePhotographer(photo.savedPhotographer, photographerProfile));
    }

    private void updateSaveButton() {
        PreviewPhoto photo = displayedPhoto;
        boolean hasRaw = photo != null && (photo.rawFile != null || rawCameraPath(photo) != null);
        saveButton.setVisibility(photo != null ? View.VISIBLE : View.GONE);
        saveRawButton.setVisibility(hasRaw ? View.VISIBLE : View.GONE);
        if (photo == null) {
            return;
        }
        updateSaveAction(saveButton, SaveFormat.JPEG, jpegSavedWithCurrentAttribution(photo));
        updateSaveAction(saveRawButton, SaveFormat.RAW, photo.rawSaved);
    }

    private void updateSaveAction(Button button, SaveFormat format, boolean saved) {
        boolean saving = savingPhoto == displayedPhoto && savingFormat == format;
        button.setText(saved ? format + " saved" : saving ? "Saving…" : "Save " + format);
        reviewIcon(button, saved ? R.drawable.ic_review_saved : R.drawable.ic_review_save, WHITE);
        button.setEnabled(savingPhoto == null && !saved);
        button.setContentDescription(format == SaveFormat.JPEG && displayedPhoto.rawPreview && !saving && !saved
                ? "Save embedded preview as JPEG" : button.getText());
    }

    private void saveDisplayedPhoto(SaveFormat format) {
        PreviewPhoto photo = displayedPhoto;
        if (languageRestartPending || photo == null || savingPhoto != null || (format == SaveFormat.RAW ? photo.rawSaved : jpegSavedWithCurrentAttribution(photo))) {
            return;
        }
        String path = rawCameraPath(photo);
        if (format == SaveFormat.RAW && photo.rawFile == null && path == null) {
            return;
        }
        savingPhoto = photo;
        savingFormat = format;
        updateSaveButton();
        if (format == SaveFormat.RAW && photo.rawFile == null) {
            waitingForRaw = true;
            rawSaveRequest.set(new RawSaveRequest(photo, path));
        } else {
            choosePhotoDestination();
        }
    }

    private void choosePhotoDestination() {
        if (Build.VERSION.SDK_INT >= 29) {
            writePhoto(savingPhoto, null);
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(savingFormat == SaveFormat.RAW ? PhotoStorage.RAW_MIME_TYPE : "image/jpeg")
                .putExtra(Intent.EXTRA_TITLE, savingFormat == SaveFormat.RAW ? savingPhoto.rawName : savingPhoto.saveName());
        try {
            choosingDestination = true;
            startActivityForResult(intent, CREATE_PHOTO_DOCUMENT);
        } catch (ActivityNotFoundException e) {
            finishPhotoSave(savingPhoto, false, "No file picker is available");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == COPY_PHOTO_FOLDER) {
            List<String> paths = pendingCopyPaths;
            pendingCopyPaths = Collections.emptyList();
            if (resultCode == RESULT_OK && data != null && data.getData() != null && isCurrent(pendingCopyGeneration)) {
                startBatchCopy(paths, data.getData());
            }
            return;
        }
        if (requestCode != CREATE_PHOTO_DOCUMENT || !choosingDestination || savingPhoto == null) {
            return;
        }
        choosingDestination = false;
        Uri destination = data == null ? null : data.getData();
        if (resultCode == RESULT_OK && destination != null) {
            writePhoto(savingPhoto, destination);
        } else {
            finishPhotoSave(savingPhoto, false, null);
        }
    }

    private void writePhoto(PreviewPhoto photo, Uri destination) {
        boolean raw = savingFormat == SaveFormat.RAW;
        PhotographerProfile photographer = raw ? null : photographerProfile;
        Location fix = !raw && geotaggingEnabled && captureLocation.hasPermission() ? photo.location : null;
        CompletableFuture<String> address = photo.address;
        PhotoConditions conditions = !raw && conditionsEnabled && captureLocation.hasPermission()
                ? photo.conditions : null;
        photoStorage.execute(() -> {
            File taggedCopy = null;
            File conditionsCopy = null;
            File authoredCopy = null;
            CaptureWeather.Reading weather = null;
            boolean conditionsError = false;
            try {
                if (fix != null) {
                    try {
                        taggedCopy = File.createTempFile("geotag-", ".jpg", getCacheDir());
                        JpegGeotag.writeCopy(photo.file, taggedCopy, fix, addressForSave(address));
                    } catch (IOException | RuntimeException e) {
                        if (taggedCopy != null) {
                            taggedCopy.delete();
                            taggedCopy = null;
                        }
                    }
                }
                File source = raw ? photo.rawFile : taggedCopy == null ? photo.file : taggedCopy;
                if (conditions != null) {
                    weather = conditions.weatherForSave();
                    try {
                        conditionsCopy = File.createTempFile("conditions-", ".jpg", getCacheDir());
                        org.json.JSONObject report = new org.json.JSONObject(conditions.toJson(weather));
                        String savedAddress = address.getNow(null);
                        if (savedAddress != null) {
                            report.put("address", savedAddress);
                        }
                        JpegConditions.writeCopy(source, conditionsCopy, report.toString());
                        source = conditionsCopy;
                    } catch (IOException | RuntimeException | org.json.JSONException failure) {
                        deletePreviewFile(conditionsCopy);
                        conditionsCopy = null;
                        conditionsError = true;
                    }
                }
                if (photographer != null) {
                    authoredCopy = File.createTempFile("photographer-", ".jpg", getCacheDir());
                    photographer.writeCopy(source, authoredCopy, getCacheDir());
                    source = authoredCopy;
                }
                if (destination == null && raw) {
                    PhotoStorage.saveRawToDownloads(getContentResolver(), source, photo.rawName);
                } else if (destination == null) {
                    PhotoStorage.saveToGallery(getContentResolver(), source, photo.saveName());
                } else {
                    PhotoStorage.saveToDocument(getContentResolver(), source, destination);
                }
                String message = raw ? destination == null ? "RAW saved to Download/5D Link" : "RAW saved"
                        : conditionsError ? "Photo saved without conditions · metadata could not be written"
                        : conditionsCopy != null ? weather == null ? "Photo saved with conditions · weather unavailable"
                                : "Photo saved with conditions"
                        : fix != null && taggedCopy == null ? "Photo saved without location"
                        : taggedCopy != null ? "Photo saved with location"
                        : photo.rawPreview ? "RAW preview saved as JPEG"
                        : destination == null ? "Saved to Pictures/5D Link" : "Photo saved";
                main.post(() -> {
                    if (!raw) {
                        photo.jpegExported = true;
                        photo.savedPhotographer = photographer;
                    }
                    finishPhotoSave(photo, true, message);
                });
            } catch (IOException | RuntimeException e) {
                main.post(() -> {
                    if (!destroyed) {
                        log("Save " + photo.name + " failed: " + e.getMessage());
                    }
                    finishPhotoSave(photo, false, "Could not save photo");
                });
            } finally {
                deletePreviewFile(conditionsCopy);
                deletePreviewFile(authoredCopy);
                if (taggedCopy != null) {
                    taggedCopy.delete();
                }
            }
        });
    }

    private String addressForSave(CompletableFuture<String> address) {
        try {
            return address.get(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException | TimeoutException e) {
            return null;
        }
    }

    private void finishPhotoSave(PreviewPhoto photo, boolean saved, String message) {
        choosingDestination = false;
        savingPhoto = null;
        waitingForRaw = false;
        if (savingFormat == SaveFormat.RAW) {
            photo.rawSaved = saved;
        } else {
            photo.saved = saved;
        }
        savingFormat = null;
        discardPhoto(photo);
        if (!destroyed) {
            updateSaveButton();
            if (message != null) {
                Toast.makeText(this, AppText.ui(this, message), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private DecodedPreview decodeJpeg(PreviewPhoto photo) throws IOException {
        File jpeg = photo.file;
        if (Build.VERSION.SDK_INT >= 28) {
            int[] sample = {1};
            Bitmap bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(jpeg), (decoder, info, source) -> {
                sample[0] = sampleSize(info.getSize().getWidth(), info.getSize().getHeight());
                decoder.setTargetSampleSize(sample[0]);
            });
            return new DecodedPreview(bitmap, sample[0] == 1);
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(jpeg.getAbsolutePath(), options);
        options.inJustDecodeBounds = false;
        options.inSampleSize = sampleSize(options.outWidth, options.outHeight);
        return new DecodedPreview(orientBitmap(BitmapFactory.decodeFile(jpeg.getAbsolutePath(), options), photo.metadata),
                options.inSampleSize == 1);
    }

    private Bitmap orientBitmap(Bitmap bitmap, PhotoMetadata metadata) {
        if (bitmap == null || (metadata.rotation == 0 && !metadata.flipped)) {
            return bitmap;
        }
        Matrix matrix = new Matrix();
        if (metadata.flipped) {
            matrix.setScale(-1, 1);
        }
        matrix.postRotate(metadata.rotation);
        Bitmap oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, false);
        if (oriented != bitmap) {
            bitmap.recycle();
        }
        return oriented;
    }

    private static int sampleSize(int width, int height) {
        int sample = 1;
        while ((long) width * height > MAX_PREVIEW_PIXELS) {
            sample *= 2;
            width /= 2;
            height /= 2;
        }
        return sample;
    }

    private void finishSession(String message) {
        ++generation;
        captureSession = false;
        remoteShutterInProgress = false;
        remoteShutterButton.setVisibility(View.GONE);
        updateLocationTracking();
        reviewRequested.set(null);
        refreshProgress.setVisibility(View.GONE);
        clearGallery();
        selectedDevice = null;
        updateHistoryControls();
        clearPermissionRequest();
        setConnecting(false);
        showConnectionState("Camera disconnected");
        renderCameraTelemetry(null);
        reviewButton.setEnabled(false);
        reviewButton.setVisibility(View.GONE);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        boolean hasPhoto = preview.getDrawable() != null;
        boolean hasDashboardPhoto = dashboardCapture() != null;
        monitorButton.setEnabled(hasDashboardPhoto || hasPhoto);
        monitorButton.setVisibility(hasDashboardPhoto || hasPhoto ? View.VISIBLE : View.GONE);
        updateStatus(message);
        if (fullscreen.getVisibility() == View.VISIBLE) {
            if (hasPhoto) {
                Toast.makeText(this, AppText.ui(this, message), Toast.LENGTH_SHORT).show();
            } else {
                showDashboard();
            }
        }
    }

    private void clearGallery() {
        galleryRequest.set(null);
        pendingCopyPaths = Collections.emptyList();
        BatchCopy disconnectedBatch = batchCopy.getAndSet(null);
        if (disconnectedBatch != null) {
            disconnectedBatch.stopping = true;
            if (!destroyed) {
                Toast.makeText(this, AppText.ui(this, "Copy interrupted · completed copies stay on your phone"), Toast.LENGTH_SHORT).show();
            }
        }
        BatchDelete deletion=batchDelete.getAndSet(null);
        if(deletion!=null) {
            deletion.stopping=true;
            if(!destroyed) Toast.makeText(this,AppText.ui(this,"Deletion interrupted. Some selected files may already be deleted."),Toast.LENGTH_LONG).show();
        }
        rawSaveRequest.set(null);
        rawPathsByStem.clear();
        if (waitingForRaw) {
            finishPhotoSave(savingPhoto, false, destroyed ? null : "Camera disconnected before the RAW could be saved");
        }
        thumbnailInFlight.set(null);
        thumbnailRequests.set(Collections.emptyList());
        cardThumbnails.evictAll();
        failedThumbnails.clear();
        cardOpenRequested = false;
        filteredReview = false;
        cardReviewPath = null;
        cameraGallery.clear();
        if (destroyed) {
            recentEntries.clear();
        } else {
            updateRecentGallery();
        }
        updateHistoryControls();
    }

    private void clearPermissionRequest() {
        if (permissionRequest != null) {
            permissionRequest.cancel();
            permissionRequest = null;
        }
    }

    private void setConnecting(boolean connecting) {
        connectButton.setVisibility(connecting ? View.GONE : View.VISIBLE);
        disconnectButton.setVisibility(connecting ? View.VISIBLE : View.GONE);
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

    private void showCaptureReady() {
        updateStatus(null);
        log("Ready · press the camera shutter");
    }

    private void updateStatus(String message) {
        status.setText(message);
        status.setVisibility(message == null ? View.GONE : View.VISIBLE);
        if (message != null) {
            log(message);
        }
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
            Toast.makeText(this, AppText.ui(this, "Diagnostics copied"), Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleDiagnostics() {
        boolean expand = diagnosticsBody.getVisibility() != View.VISIBLE;
        diagnosticsBody.setVisibility(expand ? View.VISIBLE : View.GONE);
        if (expand) settingsPage.post(() -> settingsPage.smoothScrollTo(0, diagnosticsCard.getTop()));
        diagnosticsButton.setText(expand ? "Connection diagnostics  ⌃" : "Connection diagnostics  ⌄");
    }

    private void renderLatestCapture(PreviewPhoto photo) {
        photoTitle.setText(latestCapture == null ? "Card photo" : "Latest capture");
        emptyPhoto.setVisibility(View.GONE);
        dashboardInfoButton.setVisibility(View.VISIBLE);
        dashboardPhoto.setImageBitmap(photo.thumbnail);
        dashboardPhoto.setVisibility(photo.thumbnail != null ? View.VISIBLE : View.GONE);
        dashboardPhoto.setContentDescription("Open " + photo.name + " full screen");
        String mode = photo.metadata.shootingMode;
        photoShootingMode.setText(photo.rawPreview ? (mode == null ? "RAW preview" : mode + " · RAW preview") : mode);
        photoShootingMode.setVisibility(mode != null || photo.rawPreview ? View.VISIBLE : View.GONE);
        renderExposure(photoExposure, photo.metadata.exposure);
    }

    private String galleryKey(PreviewPhoto photo) {
        if (photo.cameraPath != null && photo.cameraSession == generation) {
            return photo.cameraPath;
        }
        return photo.file.getName() + "/" + photo.name;
    }

    private void updateRecentGallery() {
        recentEntries.clear();
        if (latestCapture != null) {
            recentEntries.put(galleryKey(latestCapture), latestCapture);
        }
        for (int i = recentPhotos.size() - 1; i >= 0; i--) {
            PreviewPhoto photo = recentPhotos.get(i);
            recentEntries.putIfAbsent(galleryKey(photo), photo);
        }
        List<String> recent = new ArrayList<>();
        List<String> downloaded = new ArrayList<>();
        recentEntries.forEach((key, photo) -> (photo.downloadedFromGallery ? downloaded : recent).add(key));
        cameraGallery.setCachedPaths(recent, downloaded);
    }

    private LinearLayout exposureRow(LinearLayout parent) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        scroll.addView(row);
        parent.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private void renderExposure(LinearLayout row, List<String> labels) {
        row.removeAllViews();
        row.setVisibility(labels.isEmpty() ? View.GONE : View.VISIBLE);
        for (String value : labels) {
            TextView chip = label(value, SMALL_TEXT, WHITE);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(SPACE), dp(SPACE_SMALL), dp(SPACE), dp(SPACE_SMALL));
            chip.setBackground(surface(CONTROL, BORDER, BUTTON_RADIUS));
            chip.setSingleLine(true);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(CHIP_HEIGHT));
            params.setMargins(dp(SPACE / 2), dp(SPACE), dp(SPACE / 2), dp(SPACE));
            row.addView(chip, params);
        }
    }

    private void showPhotoInfo() {
        if (displayedPhoto != null) {
            showPhotoInfo(displayedPhoto);
        }
    }

    private void showPhotoInfo(PreviewPhoto photo) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = column();
        body.setPadding(dp(20), dp(8), dp(20), dp(16));
        scroll.addView(body);
        TextView addressValue = null;
        Button retryAddress = null;
        if (photo.location != null) {
            addMetadataRow(body, "Location", String.format(Locale.US, "%.5f°, %.5f°",
                    photo.location.getLatitude(), photo.location.getLongitude()));
            addressValue = addMetadataRow(body, "Address", "");
            addressValue.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            retryAddress = button("Retry address lookup", null);
            addSection(body, retryAddress);
        }
        for (String detail : photo.metadata.details) {
            addMetadataRow(body, detail);
        }
        if (photo.width > 0 && photo.height > 0) {
            addSection(body, label(photo.width + " × " + photo.height
                    + (photo.rawPreview ? " · Embedded JPEG preview from CR2" : " · JPEG"), 13, MUTED));
        }
        addPhotoFileSizes(body, photo);
        addPhotographerInfo(body, photo);
        LinearLayout conditionsBody = null;
        if (photo.conditions != null) {
            conditionsBody = column();
            addSection(body, conditionsBody);
        }
        if (photo.histogram != null) {
            addHistogramControls(body, photo);
        }
        AlertDialog.Builder info = new InterfaceDialog(this)
                .setTitle(photo.name)
                .setView(scroll)
                .setPositiveButton("Done", null);
        if (!photo.metadata.sections.isEmpty()) {
            info.setNeutralButton("Detailed metadata", (dialog, which) -> showDetailedMetadata(photo));
        }
        AlertDialog dialog = info.show();
        if (addressValue != null) {
            showAddress(photo, dialog, addressValue, retryAddress);
        }
        if (conditionsBody != null) {
            showConditions(photo, dialog, conditionsBody);
        }
    }

    private void showConditions(PreviewPhoto photo, AlertDialog dialog, LinearLayout body) {
        PhotoConditions report = photo.conditions;
        body.removeAllViews();
        body.addView(heading("Photography conditions", TITLE_TEXT));
        String recorded = java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.MEDIUM, java.text.DateFormat.MEDIUM).format(new java.util.Date(report.captureTime));
        addMetadataRow(body, "Phone capture time", recorded);
        if (report.location != null && photo.location == null) {
            addMetadataRow(body, "Capture location", String.format(Locale.US, "%.5f°, %.5f°",
                    report.location.getLatitude(), report.location.getLongitude()));
        }
        if (report.location != null && report.location.hasAccuracy()) {
            addMetadataRow(body, "Location accuracy", String.format(Locale.getDefault(), "±%.0f m",
                    report.location.getAccuracy()));
        }
        if (report.sun != null) {
            addMetadataRow(body, "Sun elevation", String.format(Locale.getDefault(), "%.1f°%s",
                    report.sun.elevation, report.sun.elevation < 0 ? " · below horizon" : ""));
            addMetadataRow(body, "Sun direction", String.format(Locale.getDefault(), "%.1f° · true north",
                    report.sun.azimuth));
        }
        CompletableFuture<CaptureWeather.Reading> lookup = report.weather;
        if (!lookup.isDone()) {
            addMetadataRow(body, "Weather", "Looking up capture conditions…");
            lookup.thenRun(() -> main.post(() -> {
                if (!destroyed && dialog.isShowing() && photo.conditions == report && report.weather == lookup) {
                    showConditions(photo, dialog, body);
                }
            }));
        } else {
            CaptureWeather.Reading weather = lookup.getNow(null);
            if (weather == null) {
                addMetadataRow(body, "Weather", report.location == null
                        ? "Unavailable · no fresh capture location"
                        : "Unavailable · check internet connection");
                if (report.location != null && conditionsEnabled && captureLocation.hasPermission()) {
                    Button retry = button("Retry weather", view -> {
                        if (conditionsEnabled && captureLocation.hasPermission()) {
                            report.weather = captureWeather.request(report.location, report.captureTime, true);
                            showConditions(photo, dialog, body);
                        }
                    });
                    addSection(body, retry);
                }
            } else {
                if (weather.description != null) addMetadataRow(body, "Weather", weather.description);
                if (weather.temperature != null) addMetadataRow(body, "Temperature",
                        String.format(Locale.getDefault(), "%.1f °C", weather.temperature));
                if (weather.humidity != null) addMetadataRow(body, "Humidity",
                        String.format(Locale.getDefault(), "%.0f%%", weather.humidity));
                if (weather.windSpeed != null) addMetadataRow(body, "Wind speed",
                        String.format(Locale.getDefault(), "%.1f km/h", weather.windSpeed));
                String estimateTime = java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(new java.util.Date(weather.timeMillis));
                addMetadataRow(body, "Hourly weather estimate", estimateTime);
            }
        }
        TextView source = label("", SMALL_TEXT, MUTED);
        source.setText(android.text.Html.fromHtml(
                AppText.ui(this,"Weather estimates by") + " <a href=\"https://open-meteo.com/\">Open-Meteo</a> · CC BY 4.0",
                android.text.Html.FROM_HTML_MODE_LEGACY));
        source.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        source.setLinkTextColor(RED);
        source.setPadding(0, dp(8), 0, 0);
        body.addView(source);
    }

    private void showAddress(PreviewPhoto photo, AlertDialog dialog, TextView value, Button retry) {
        boolean lookupAllowed = (geotaggingEnabled || conditionsEnabled) && captureLocation.hasPermission();
        retry.setOnClickListener(view -> {
            if ((geotaggingEnabled || conditionsEnabled) && captureLocation.hasPermission()) {
                photo.address = captureLocation.lookUpAddress(photo.location);
            }
            showAddress(photo, dialog, value, retry);
        });
        CompletableFuture<String> lookup = photo.address;
        retry.setVisibility(View.GONE);
        if (lookup.isDone()) {
            String address = lookup.getNow(null);
            value.setText(address == null ? "Address unavailable" : address);
            retry.setVisibility(address == null && lookupAllowed ? View.VISIBLE : View.GONE);
        } else {
            value.setText("Looking up address…");
            lookup.thenRun(() -> main.post(() -> {
                if (dialog.isShowing() && photo.address == lookup) {
                    showAddress(photo, dialog, value, retry);
                }
            }));
        }
    }

    private void addPhotoFileSizes(LinearLayout parent, PreviewPhoto photo) {
        if (photo.file.isFile()) {
            addMetadataRow(parent, photo.rawPreview ? "Embedded JPEG size" : "JPEG file size",
                    megabytes(photo.file.length()));
        }
        if (photo.rawFile != null && photo.rawFile.isFile()) {
            addMetadataRow(parent, "RAW file size", megabytes(photo.rawFile.length()));
        }
    }

    private static String megabytes(long bytes) {
        return String.format(Locale.getDefault(), "%.2f MB", bytes / 1_000_000.0);
    }

    private void addPhotographerInfo(LinearLayout parent, PreviewPhoto photo) {
        LinearLayout group = card();
        group.addView(heading("Photographer & copyright", TITLE_TEXT));
        if (photo.jpegExported) {
            addMetadataRow(group, "Last saved JPEG", photo.savedPhotographer == null
                    ? "No photographer information added" : "Photographer information embedded");
            if (photo.savedPhotographer != null) addPhotographerFields(group, photo.savedPhotographer);
        }
        PhotographerProfile next = photographerProfile;
        if (!photo.jpegExported || !samePhotographer(next, photo.savedPhotographer)) {
            addMetadataRow(group, "Next JPEG save", next == null ? "Photographer information is off" : "Will embed these details");
            if (next != null) addPhotographerFields(group, next);
        }
        addSection(group, label("These details apply to JPEG copies saved to your phone. The original camera file keeps its metadata.", SMALL_TEXT, MUTED));
        addSection(parent, group);
    }

    private void addPhotographerFields(LinearLayout parent, PhotographerProfile profile) {
        if (!profile.name.isEmpty()) addMetadataRow(parent, "Photographer", profile.name);
        if (!profile.copyright.isEmpty()) addMetadataRow(parent, "Copyright", profile.copyright);
        if (!profile.email.isEmpty()) addMetadataRow(parent, "Contact email", profile.email);
        if (!profile.phone.isEmpty()) addMetadataRow(parent, "Contact phone", profile.phone);
        if (!profile.website.isEmpty()) addMetadataRow(parent, "Contact website", profile.website);
    }

    private void showDetailedMetadata(PreviewPhoto photo) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout details = column();
        details.setPadding(dp(20), dp(4), dp(20), dp(16));
        scroll.addView(details);
        addPhotographerInfo(details, photo);
        List<PhotoMetadata.Section> organized = PhotoDetails.organize(photo.metadata);
        for (PhotoMetadata.Section section : organized) {
            LinearLayout group = card();
            group.addView(heading(section.title, 16));
            for (String entry : section.entries) {
                addMetadataRow(group, entry);
            }
            addSection(details, group);
        }
        if (organized.isEmpty()) {
            details.addView(label("This JPEG only contains technical fields.", 14, MUTED));
        }
        new InterfaceDialog(this)
                .setTitle("Detailed metadata")
                .setView(scroll)
                .setNegativeButton("Back to Info", (dialog, which) -> showPhotoInfo(photo))
                .setPositiveButton("Technical fields", (dialog, which) -> showTechnicalMetadata(photo))
                .show();
    }

    private void showTechnicalMetadata(PreviewPhoto photo) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout details = column();
        details.setPadding(dp(20), dp(4), dp(20), dp(16));
        scroll.addView(details);
        addPhotographerInfo(details, photo);
        for (PhotoMetadata.Section section : photo.metadata.sections) {
            addSection(details, heading(section.title, 16));
            TextView entries = label(String.join("\n", section.entries), 13, WHITE);
            entries.setTextIsSelectable(true);
            entries.setPadding(0, dp(6), 0, dp(6));
            details.addView(entries);
        }
        new InterfaceDialog(this)
                .setTitle("Technical fields")
                .setView(scroll)
                .setNegativeButton("Back to details", (dialog, which) -> showDetailedMetadata(photo))
                .setPositiveButton("Done", null)
                .show();
    }

    private void addMetadataRow(LinearLayout parent, String entry) {
        int split = entry.indexOf(PhotoDetails.SEPARATOR);
        if (split >= 0) {
            addMetadataRow(parent, entry.substring(0, split),
                    entry.substring(split + PhotoDetails.SEPARATOR.length()));
        }
    }

    private TextView addMetadataRow(LinearLayout parent, String name, String text) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, dp(6), 0, dp(6));
        TextView key = label(name, 13, MUTED);
        key.setPadding(0, 0, dp(8), 0);
        row.addView(key, new LinearLayout.LayoutParams(0, -2, 2));
        TextView value = new TextView(this);
        UiStyle.text(value, BODY_TEXT, WHITE, false);
        value.setText(name.equals("Weather") || name.equals("Next JPEG save") || name.equals("Last saved JPEG") ? AppText.ui(this,text) : text);
        row.addView(value, new LinearLayout.LayoutParams(0, -2, 3));
        parent.addView(row);
        return value;
    }

    private void addHistogramControls(LinearLayout body, PreviewPhoto photo) {
        PhotoHistogram histogram = photo.histogram;
        addSection(body, heading("Histogram", TITLE_TEXT));
        HistogramView plot = new HistogramView(this, histogram);
        plot.setBackground(surface(BLACK, BORDER, BUTTON_RADIUS));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, dp(112));
        size.topMargin = dp(6);
        body.addView(plot, size);
        Switch rgb = new Switch(this);
        rgb.setText(AppText.ui(this,"RGB channels"));
        rgb.setMinHeight(dp(BUTTON_HEIGHT));
        UiStyle.text(rgb, BODY_TEXT, WHITE, false);
        rgb.setOnCheckedChangeListener((view, enabled) -> plot.showRgb(enabled));
        body.addView(rgb);
        Switch clipping = new Switch(this);
        clipping.setText(AppText.ui(this,"Clipping indicators"));
        clipping.setMinHeight(dp(BUTTON_HEIGHT));
        UiStyle.text(clipping, BODY_TEXT, WHITE, false);
        body.addView(clipping);
        TextView values = label(String.format(Locale.getDefault(),
                "Red highlights   %.1f%%   ·   Blue shadows   %.1f%%\nEstimated from the JPEG preview. Highlights count any channel at 255. Shadows count pixels with all channels at 0.",
                100.0 * histogram.highlights / histogram.pixelCount,
                100.0 * histogram.shadows / histogram.pixelCount), 13, MUTED);
        values.setVisibility(View.GONE);
        body.addView(values);
        ImageView map = new ImageView(this);
        map.setScaleType(ImageView.ScaleType.FIT_CENTER);
        map.setContentDescription("Clipping map with red highlights and blue shadows");
        map.setVisibility(View.GONE);
        body.addView(map, new LinearLayout.LayoutParams(-1, dp(128)));
        clipping.setOnCheckedChangeListener((view, enabled) -> {
            if (enabled && map.getDrawable() == null) {
                map.setImageBitmap(clippingMap(photo.thumbnail));
            }
            map.setVisibility(enabled ? View.VISIBLE : View.GONE);
            values.setVisibility(enabled ? View.VISIBLE : View.GONE);
        });
    }

    private Bitmap clippingMap(Bitmap thumbnail) {
        int width = thumbnail.getWidth();
        int height = thumbnail.getHeight();
        int[] pixels = new int[width * height];
        thumbnail.getPixels(pixels, 0, width, 0, 0, width, height);
        for (int i = 0; i < pixels.length; i++) {
            if (PhotoHistogram.isHighlight(pixels[i])) {
                pixels[i] = 0xfffa4658;
            } else if (PhotoHistogram.isShadow(pixels[i])) {
                pixels[i] = 0xff5289f8;
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    private void showFullscreen() {
        bottomNavigation.setVisibility(View.GONE);
        settingsPage.setVisibility(View.GONE);
        guidePage.setVisibility(View.GONE);
        gridOpen = false;
        cameraGallery.pauseThumbnails();
        cameraGallery.setVisibility(View.GONE);
        dashboard.setVisibility(View.GONE);
        monitorStatus.setVisibility(preview.getDrawable() == null ? View.VISIBLE : View.GONE);
        if (fullscreen.getVisibility() != View.VISIBLE) {
            setMonitorControlsVisible(false);
        }
        fullscreen.setVisibility(View.VISIBLE);
        fullscreen.requestApplyInsets();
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

    private void restoreSystemBars() {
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
        if (gridOpen && cameraGallery.endSelection()) {
            return;
        }
        if (fullscreen.getVisibility() == View.VISIBLE || !selectedTab.equals("Capture")) {
            showDashboard();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        main.removeCallbacks(languageRestartCheck);
        dashboardBackdropShade.animate().cancel();
        captureLocation.close();
        captureWeather.close();
        ++generation;
        clearGallery();
        PreviewPhoto capture = latestCapture;
        latestCapture = null;
        discardPhoto(capture);
        setDisplayedPhoto(null);
        while (!recentPhotos.isEmpty()) {
            discardPhoto(recentPhotos.remove(recentPhotos.size() - 1));
        }
        if (choosingDestination) {
            finishPhotoSave(savingPhoto, false, null);
        }
        clearPermissionRequest();
        unregisterReceiver(permissionReceiver);
        unregisterReceiver(usbAttachmentReceiver);
        worker.shutdown();
        photoStorage.shutdown();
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
        TextView view = new InterfaceTextView(this);
        view.setText(text);
        UiStyle.text(view, size == 13 ? BODY_TEXT : size, color, false);
        return view;
    }

    private TextView heading(String text, int size) {
        TextView view = label(text, size, WHITE);
        view.setTypeface(MEDIUM_FACE);
        return view;
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private LinearLayout card() {
        LinearLayout view = column();
        view.setPadding(dp(SECTION_GAP), dp(SECTION_GAP), dp(SECTION_GAP), dp(SECTION_GAP));
        view.setBackground(surface(GRAPHITE, BORDER, CARD_RADIUS));
        return view;
    }

    private void addSection(LinearLayout parent, View view) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(SECTION_GAP);
        parent.addView(view, params);
    }

    private void addAction(LinearLayout parent, View view) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        if (parent.getDividerDrawable() == null) {
            GradientDrawable gap = new GradientDrawable();
            gap.setColor(Color.TRANSPARENT);
            gap.setSize(dp(SPACE), 1);
            parent.setDividerDrawable(gap);
            parent.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        }
        parent.addView(view, params);
    }

    private GradientDrawable surface(int fill, int border, int radius) {
        return UiStyle.shape(this, fill, border, radius);
    }

    private RippleDrawable touchSurface(int fill, int border, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x28ffffff), surface(fill, border, radius), null);
    }

    private Button button(String text, View.OnClickListener action) {
        Button view = new CenteredButton(this);
        view.setText(text);
        UiStyle.button(view, false);
        view.setOnClickListener(action);
        return view;
    }

    private void addReviewAction(Button action) {
        // Equal-width actions remain inside one dock, including at 320 dp width.
        float fontScale = getResources().getConfiguration().fontScale;
        int height = Math.max(REVIEW_HEIGHT, Math.round(40 + 32 * fontScale));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(height), 1);
        action.setMinimumWidth(0);
        action.setMinWidth(0);
        action.setPadding(dp(SPACE_SMALL), dp(SPACE), dp(SPACE_SMALL), dp(SPACE));
        action.setGravity(Gravity.CENTER);
        action.setMaxLines(2);
        action.setTextSize(SMALL_TEXT);
        params.setMarginStart(dp(REVIEW_GAP_DP) / 2);
        params.setMarginEnd(dp(REVIEW_GAP_DP) / 2);
        monitorControls.addView(action, params);
    }

    private Button reviewAction(String text, int icon, int color, View.OnClickListener action) {
        Button view = button(text, action);
        view.setMinimumWidth(dp(56));
        view.setTextSize(SMALL_TEXT);
        view.setIncludeFontPadding(false);
        view.setPadding(dp(8), dp(5), dp(8), dp(5));
        view.setCompoundDrawablePadding(dp(SPACE_SMALL));
        reviewIcon(view, icon, color);
        return view;
    }

    private Button reviewArrow(String description, int icon, View.OnClickListener action) {
        Button view = reviewAction("", icon, WHITE, action);
        view.setMinimumWidth(dp(BUTTON_HEIGHT));
        view.setTextSize(1);
        view.setCompoundDrawablePadding(0);
        view.setContentDescription(description);
        view.setTooltipText(description);
        return view;
    }

    private void reviewIcon(Button view, int icon, int color) {
        ColorStateList tint = new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{DISABLED, color});
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(0, icon, 0, 0);
        view.setCompoundDrawableTintList(tint);
        view.setTextColor(tint);
    }

    private void decorateButton(Button button, int icon) {
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        button.setCompoundDrawablePadding(dp(6));
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
