package com.fivedlink.app;

import static com.fivedlink.app.UiStyle.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

final class CameraGalleryView extends LinearLayout {
    private final TextView status;
    private final ConnectionPulse connectionPulse;
    private final EditText search;
    private final GridView grid;
    private final Button refreshButton;
    private List<String> recentPaths = Collections.emptyList();
    private List<String> cachedCardPaths = Collections.emptyList();
    private List<String> photoOrder = Collections.emptyList();
    private final FileAdapter adapter;
    private final Consumer<List<String>> visibleFiles;
    private final Runnable reportVisible = this::reportVisibleFiles;
    private final List<String> paths = new ArrayList<>();
    private boolean loaded;
    private boolean connected;
    private String busyMessage;
    private Button selectButton;
    private Button copyButton;
    private Button deleteButton;
    private Button stopButton;
    private LinearLayout selectionActions;
    private boolean selecting;
    private boolean copying;
    private final Set<String> selected = new LinkedHashSet<>();

    CameraGalleryView(Context context, Button back, Button refreshButton, Consumer<String> openPhoto,
                      Function<String, Bitmap> thumbnail, Consumer<List<String>> visibleFiles) {
        super(context);
        this.refreshButton = refreshButton;
        this.visibleFiles = visibleFiles;
        setOrientation(VERTICAL);
        setPadding(dp(PAGE_INSET), dp(SECTION_GAP), dp(PAGE_INSET), dp(SECTION_GAP));
        setFocusableInTouchMode(true);

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout backSlot = new FrameLayout(context);
        FrameLayout refreshSlot = new FrameLayout(context);
        header.addView(backSlot, new LayoutParams(0, -2, 1));
        backSlot.addView(back, new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL));
        TextView title = text("Gallery", TITLE_TEXT, WHITE);
        title.setTypeface(MEDIUM_FACE);
        title.setPadding(dp(SPACE), 0, dp(SPACE), 0);
        title.setGravity(Gravity.CENTER);
        header.addView(title, new LayoutParams(-2, -2));
        header.addView(refreshSlot, new LayoutParams(0, -2, 1));
        refreshSlot.addView(refreshButton, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        addView(header);

        status = text("", BODY_TEXT, MUTED);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(0, dp(SPACE), 0, dp(SPACE));
        LinearLayout statusRow = new LinearLayout(context);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.addView(status, new LayoutParams(0, -2, 1));
        connectionPulse = new ConnectionPulse(context);
        statusRow.addView(connectionPulse, new LayoutParams(dp(24), dp(24)));
        addView(statusRow);

        search = new EditText(context);
        search.setSingleLine(true);
        UiStyle.input(search);
        search.setHint(AppText.ui(context, "Find a filename or folder"));
        addView(search, new LayoutParams(-1, -2));

        grid = new GridView(context);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(100));
        grid.setHorizontalSpacing(dp(SPACE));
        grid.setVerticalSpacing(dp(SPACE));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setClipToPadding(false);
        grid.setPadding(0, dp(SPACE), 0, dp(SPACE));
        addView(grid, new LayoutParams(-1, 0, 1));
        adapter = new FileAdapter(thumbnail);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) -> {
            if (!copying) {
                String path = adapter.getItem(position);
                if (selecting) {
                    toggleSelection(path);
                } else {
                    openPhoto.accept(path);
                }
            }
        });
        grid.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {
                if (state == SCROLL_STATE_IDLE) {
                    scheduleVisibleFiles();
                } else {
                    removeCallbacks(reportVisible);
                    visibleFiles.accept(Collections.emptyList());
                }
            }
            @Override public void onScroll(AbsListView view, int first, int count, int total) {
                scheduleVisibleFiles();
            }
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                updateResults();
                grid.setSelection(0);
            }
            @Override public void afterTextChanged(Editable text) { }
        });
        updateResults();
    }

    void addCopyControls(Button select, Button copy, Button stop, Consumer<List<String>> copyPhotos) {
        selectButton = select;
        copyButton = copy;
        stopButton = stop;
        select.setOnClickListener(view -> {
            if (selecting) {
                endSelection();
            } else {
                selecting = true;
                adapter.notifyDataSetChanged();
                updateControls();
            }
        });
        copy.setOnClickListener(view -> copyPhotos.accept(new ArrayList<>(selected)));
        selectionActions = new LinearLayout(getContext());
        selectionActions.setGravity(Gravity.CENTER);
        selectionActions.addView(select);
        LayoutParams copyLayout = new LayoutParams(-2, -2);
        copyLayout.setMarginStart(dp(8));
        selectionActions.addView(copy, copyLayout);
        LayoutParams stopLayout = new LayoutParams(-2, -2);
        stopLayout.setMarginStart(dp(SPACE));
        selectionActions.addView(stop, stopLayout);
        LayoutParams selectionLayout = new LayoutParams(-1, -2);
        selectionLayout.topMargin = dp(SPACE);
        selectionLayout.bottomMargin = dp(SPACE);
        addView(selectionActions, 2, selectionLayout);
        updateControls();
    }

    void addDeleteControls(Button delete,Consumer<List<String>> deletePhotos) {
        deleteButton=delete;
        delete.setOnClickListener(view->deletePhotos.accept(new ArrayList<>(selected)));
        LayoutParams layout=new LayoutParams(-2,-2);
        layout.setMarginStart(dp(SPACE));
        selectionActions.addView(delete,2,layout);
        updateControls();
    }

    boolean endSelection() {
        if (!selecting || copying) {
            return false;
        }
        selecting = false;
        selected.clear();
        adapter.notifyDataSetChanged();
        updateControls();
        return true;
    }

    private void toggleSelection(String path) {
        if (!contains(path)) {
            return;
        }
        if (!selected.add(path)) {
            selected.remove(path);
        }
        adapter.notifyDataSetChanged();
        updateControls();
    }

    void showCopyProgress(String message) {
        copying = true;
        showBusy(message);
    }

    void finishCopy(String message) {
        copying = false;
        selecting = false;
        selected.clear();
        finishRequest(message);
    }

    void setCachedPaths(List<String> recent, List<String> downloaded) {
        recentPaths = new ArrayList<>(recent);
        cachedCardPaths = new ArrayList<>(downloaded);
        updateResults();
    }

    void connectionState(ConnectionPulse.State state) { connectionPulse.state(state); }

    void cameraActivity(boolean active) { connectionPulse.activity(active); }

    void setConnected() {
        connected = true;
        updateResults();
    }

    void showPaths(String[] files) {
        paths.clear();
        paths.addAll(Arrays.asList(files));
        loaded = true;
        busyMessage = null;
        updateResults();
    }

    boolean canRequest() {
        return connected && busyMessage == null;
    }

    boolean contains(String path) {
        return paths.contains(path);
    }

    List<String> reviewOrder(boolean filtered) {
        return filtered ? adapter.files : photoOrder;
    }

    void showBusy(String message) {
        busyMessage = message;
        status.setText(message);
        updateControls();
        visibleFiles.accept(Collections.emptyList());
    }

    void finishRequest(String error) {
        busyMessage = null;
        updateResults();
        if (error != null) {
            status.setText(error);
        }
    }

    void removeFile(String path) {
        paths.remove(path);
        updateResults();
    }

    void refreshThumbnails() {
        if (loaded && getVisibility() == VISIBLE) {
            adapter.notifyDataSetChanged();
        }
    }

    void scheduleVisibleFiles() {
        removeCallbacks(reportVisible);
        postDelayed(reportVisible, 160);
    }

    void pauseThumbnails() {
        removeCallbacks(reportVisible);
        visibleFiles.accept(Collections.emptyList());
    }

    void clear() {
        paths.clear();
        connected = false;
        busyMessage = null;
        loaded = false;
        selecting = false;
        copying = false;
        selected.clear();
        search.setText("");
        updateResults();
        pauseThumbnails();
    }

    private void reportVisibleFiles() {
        if (!isShown() || !loaded || !canRequest()) {
            return;
        }
        int first = Math.max(0, grid.getFirstVisiblePosition());
        int end = Math.min(adapter.getCount(), grid.getLastVisiblePosition() + 1);
        if (end > first) {
            List<String> visibleCardPaths = new ArrayList<>();
            for (String path : adapter.files.subList(first, end)) {
                if (contains(path)) {
                    visibleCardPaths.add(path);
                }
            }
            visibleFiles.accept(visibleCardPaths);
        }
    }

    private void updateResults() {
        Set<String> merged = new LinkedHashSet<>(recentPaths);
        merged.addAll(paths);
        merged.addAll(cachedCardPaths);
        photoOrder = new ArrayList<>(merged);
        adapter.files = filter(photoOrder, search.getText().toString());
        selected.retainAll(paths);
        adapter.notifyDataSetChanged();
        if (busyMessage != null) {
            status.setText(busyMessage);
        } else if (photoOrder.isEmpty()) {
            status.setText(loaded ? "No JPEGs on the card." : "New captures will appear here.");
        } else if (adapter.getCount() == 0) {
            status.setText("No matching photos.");
        } else {
            int count = adapter.getCount();
            status.setText(count == photoOrder.size() ? count + (count == 1 ? " photo" : " photos")
                    : count + " of " + photoOrder.size() + " photos");
        }
        updateControls();
        scheduleVisibleFiles();
    }

    private void updateControls() {
        refreshButton.setText(loaded ? "Refresh card" : "Load from camera");
        refreshButton.setVisibility(connected ? VISIBLE : GONE);
        refreshButton.setEnabled(canRequest());
        search.setVisibility(loaded && !photoOrder.isEmpty() ? VISIBLE : GONE);
        grid.setVisibility(adapter.getCount() > 0 ? VISIBLE : GONE);
        if (selectionActions != null) {
            selectionActions.setVisibility(copying || (connected && !paths.isEmpty()) ? VISIBLE : GONE);
            selectButton.setText(selecting ? "Done" : "Select");
            selectButton.setVisibility(copying ? GONE : VISIBLE);
            selectButton.setEnabled(canRequest());
            int jpegCount=0;
            for(String path:selected) if(!CaptureRecovery.isRaw(path)) jpegCount++;
            copyButton.setText(selected.isEmpty() ? "Copy" : jpegCount==selected.size()?"Copy "+jpegCount:"Copy JPEG "+jpegCount);
            copyButton.setVisibility(selecting && !copying ? VISIBLE : GONE);
            copyButton.setEnabled(jpegCount>0 && canRequest());
            if(deleteButton!=null) {
                deleteButton.setText(selected.isEmpty()?"Delete":"Delete "+selected.size());
                deleteButton.setVisibility(selecting && !copying ? VISIBLE : GONE);
                deleteButton.setEnabled(!selected.isEmpty() && canRequest());
            }
            for(Button control:new Button[]{selectButton,copyButton,deleteButton}) {
                if(control==null) continue;
                LayoutParams layout=(LayoutParams)control.getLayoutParams();
                layout.width=selecting && !copying?0:-2;
                layout.weight=selecting && !copying?1f:0f;
                control.setLayoutParams(layout);
            }
            stopButton.setVisibility(copying ? VISIBLE : GONE);
        }
    }

    static List<String> filter(List<String> paths, String query) {
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String path : paths) {
            String searchable = path.startsWith("/") ? path : path.substring(path.lastIndexOf('/') + 1);
            if (searchable.toLowerCase(Locale.ROOT).contains(normalized)) {
                matches.add(path);
            }
        }
        return matches;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new InterfaceTextView(getContext());
        view.setText(value);
        UiStyle.text(view, size, color, false);
        return view;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class FileAdapter extends BaseAdapter {
        private final Function<String, Bitmap> thumbnail;
        private List<String> files = new ArrayList<>();

        FileAdapter(Function<String, Bitmap> thumbnail) {
            this.thumbnail = thumbnail;
        }

        @Override public int getCount() { return files.size(); }
        @Override public String getItem(int position) { return files.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Tile tile = convertView instanceof Tile ? (Tile) convertView : new Tile();
            String path = getItem(position);
            String name = path.substring(path.lastIndexOf('/') + 1);
            Bitmap image = thumbnail.apply(path);
            tile.caption.setText(name);
            tile.image.setImageBitmap(image);
            tile.placeholder.setText(CaptureRecovery.isRaw(name) ? "RAW" : "JPEG");
            tile.placeholder.setVisibility(image == null ? VISIBLE : GONE);
            tile.selection.setVisibility(selecting && contains(path) ? VISIBLE : GONE);
            boolean picked = selected.contains(path);
            tile.selection.setText(picked ? "✓" : "○");
            tile.selection.setBackground(UiStyle.shape(getContext(), picked ? RED_SURFACE : GRAPHITE, BORDER, BUTTON_RADIUS));
            tile.setSelected(picked);
            tile.setContentDescription(path.startsWith("/") ? path : name);
            return tile;
        }
    }

    private final class Tile extends FrameLayout {
        final ImageView image;
        final TextView caption;
        final TextView placeholder;
        final TextView selection;

        Tile() {
            super(CameraGalleryView.this.getContext());
            setLayoutParams(new AbsListView.LayoutParams(-1, dp(112)));
            setBackground(UiStyle.shape(getContext(), CONTROL, BORDER, BUTTON_RADIUS));
            setClipToOutline(true);
            image = new ImageView(getContext());
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(image, new FrameLayout.LayoutParams(-1, -1));
            TextView format = text("JPEG", 12, MUTED);
            format.setGravity(Gravity.CENTER);
            format.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            placeholder = format;
            addView(placeholder, new FrameLayout.LayoutParams(-1, -1));
            caption = text("", SMALL_TEXT, WHITE);
            caption.setGravity(Gravity.CENTER);
            caption.setSingleLine(true);
            caption.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            caption.setBackgroundColor(0xda131417);
            caption.setPadding(dp(3), dp(4), dp(3), dp(4));
            addView(caption, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
            selection = text("", 18, WHITE);
            selection.setGravity(Gravity.CENTER);
            selection.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams selectionLayout = new FrameLayout.LayoutParams(dp(28), dp(28),
                    Gravity.TOP | Gravity.END);
            selectionLayout.setMargins(dp(5), dp(5), dp(5), dp(5));
            addView(selection, selectionLayout);
        }
    }
}
