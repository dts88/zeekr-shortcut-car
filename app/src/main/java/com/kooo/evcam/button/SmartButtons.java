/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import android.Manifest;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;

import androidx.core.content.ContextCompat;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.UserExit;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.screen.ScreenState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

public final class SmartButtons {

    private static final String TAG = "SmartButtons";

    static final long RETRY_MS = 5_000L;
    private static final String DARK = "screen dark: waiting for screen on or wake";
    static final long SETTLE_MS = 10_000L;
    static final long WATCH_MS = 2_000L;
    static final long DISCOVERY_SETTLE_MS = 200L;
    static final long RENEW_MS = 25 * 60_000L;
    private static final int PROFILE_HEADSET_CLIENT = 16;
    private static final int PROFILE_A2DP_SINK = 11;
    static final int LINK_CALLS = 1;
    static final int LINK_AUDIO = 2;
    static final long START_DELAY_MS = 500L;
    static final long STARTS_WINDOW_MS = 30_000L;
    static final int MAX_STARTS = 3;
    static final long BIND_WINDOW_MS = 30_000L;
    static final long BIND_RECHECK_MS = 1_000L;
    public static final int MAX_BOUND = 10;
    static final long BATTERY_WINDOW_MS = 10_000L;
    static final long BOOST_MS = 120_000L;
    static final long TINT_CHECK_MS = 3_000L;

    private static final int SCAN_REQUEST = 1;

    static final String STATE = "smart_button_state";
    private static final String RETIRED_BATTERY_TRY = "batteryTry.";

    public enum Listen {
        NOT_STARTED,
        DISABLED,
        EXITED,
        IDLE,
        NO_BLUETOOTH,
        BLUETOOTH_OFF,
        NO_PERMISSION,
        PARKED,
        SETTLING,
        CONNECTING,
        THROTTLED,
        STARTING,
        LISTENING,
        FAILED
    }

    public enum BindResult {
        BOUND,
        ALREADY_BOUND,
        NOT_FOUND,
        CONNECT_FAILED,
        FULL
    }

    public interface BindListener {
        void onConnecting(boolean connecting, Accessory kind);

        void onBindResult(BindResult result, String address, Accessory kind);
    }

    public static final class Pressed {
        public final int count;
        public final long lastAtWallMs;
        public final int lastGesture;
        public final boolean viaNotification;

        Pressed(int count, long lastAtWallMs, int lastGesture, boolean viaNotification) {
            this.count = count;
            this.lastAtWallMs = lastAtWallMs;
            this.lastGesture = lastGesture;
            this.viaNotification = viaNotification;
        }
    }

    private static final class Last {
        final int gesture;
        final boolean viaNotification;
        final long at;

        Last(int gesture, boolean viaNotification, long at) {
            this.gesture = gesture;
            this.viaNotification = viaNotification;
            this.at = at;
        }
    }

    static final class BatteryWindow {
        private final ArrayDeque<long[]> reads = new ArrayDeque<>();

        int add(long now, int percent) {
            reads.addLast(new long[]{now, percent});
            while (now - reads.peekFirst()[0] > BATTERY_WINDOW_MS) {
                reads.pollFirst();
            }
            int max = 0;
            for (long[] read : reads) {
                max = Math.max(max, (int) read[1]);
            }
            return max;
        }
    }

    private static volatile SmartButtons instance;

    private final Context app;
    private final Handler bt;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SharedPreferences state;
    private final BluetoothAdapter adapter;
    private final PendingIntent scanIntent;

    private boolean maybeScanning = true;
    private int scanGeneration;
    private boolean startPending;
    private final ArrayDeque<Long> starts = new ArrayDeque<>();
    private long bluetoothOnSince;
    private boolean parked;
    private long settledAt;
    private long wokeAt;
    private boolean gattStale;
    private PhoneLink phoneSeen;
    private boolean discoveringSeen;
    private ButtonLink link;
    private Set<String> scanNames = Collections.emptySet();
    private long bindUntil;
    private int bindFailures;
    private final Map<String, Last> lastPress = new HashMap<>();
    private final KnobFeel feel = new KnobFeel();
    private final Map<String, BatteryWindow> batteryWindows = new HashMap<>();
    private final Map<String, Long> boostUntil = new java.util.concurrent.ConcurrentHashMap<>();
    private final Set<String> unreadable = new HashSet<>();
    private String gattNote = "";

    private volatile Map<String, Accessory> bound = Collections.emptyMap();
    private volatile boolean enabled;
    private volatile boolean exited;
    private volatile boolean binding;
    private volatile Accessory bindKind;
    private volatile boolean scanning;
    private volatile Listen listen = Listen.NOT_STARTED;
    private volatile String listenDetail = "";
    private volatile String connecting;
    private volatile long heardAt;
    private volatile long packets;
    private volatile int failures;
    private volatile int gattReplaced;
    private volatile int throttled;
    private final Map<String, Pressed> pressed = new HashMap<>();

    private BindListener bindListener;
    private final List<Runnable> changeListeners = new ArrayList<>();

    public static synchronized void install(Context context) {
        if (instance != null) {
            return;
        }
        SmartButtons buttons = new SmartButtons(context.getApplicationContext());
        instance = buttons;
        buttons.start();
    }

    public static SmartButtons get() {
        return instance;
    }

    private SmartButtons(Context app) {
        this.app = app;
        HandlerThread thread = new HandlerThread("SmartButton");
        thread.start();
        bt = new Handler(thread.getLooper());
        state = app.getSharedPreferences(STATE, Context.MODE_PRIVATE);
        BluetoothAdapter a = null;
        try {
            BluetoothManager manager = (BluetoothManager) app.getSystemService(Context.BLUETOOTH_SERVICE);
            a = manager == null ? null : manager.getAdapter();
        } catch (RuntimeException e) {
            AppLog.w(TAG, "no Bluetooth adapter: " + e);
        }
        adapter = a;
        PendingIntent pi = null;
        try {
            int flags = PendingIntent.FLAG_UPDATE_CURRENT
                    | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0);
            pi = PendingIntent.getBroadcast(app, SCAN_REQUEST,
                    new Intent(app, ScanReceiver.class).setAction(ScanReceiver.ACTION), flags);
        } catch (RuntimeException e) {
            AppLog.w(TAG, "no PendingIntent for the scan: " + e);
        }
        scanIntent = pi;
    }

    private void start() {
        IntentFilter filter = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(adapterState, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            app.registerReceiver(adapterState, filter);
        }
        AppConfig config = new AppConfig(app);
        enabled = config.isAccessoriesEnabled();
        exited = UserExit.isExited(app);
        bound = loadBound();
        boolean parkedNow = com.kooo.evcam.screen.Parked.is();
        bt.post(() -> {
            parked = parkedNow;
            forgetRetiredState();
            ensureScan();
        });
    }

    public boolean hasBluetooth() {
        return adapter != null;
    }

    public boolean bluetoothOn() {
        try {
            return adapter != null && adapter.isEnabled();
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static String[] permissions() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}
                : new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    public static boolean canScan(Context context) {
        return granted(context, Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? Manifest.permission.BLUETOOTH_SCAN : Manifest.permission.ACCESS_FINE_LOCATION);
    }

    public static boolean canConnect(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || granted(context, Manifest.permission.BLUETOOTH_CONNECT);
    }

    private static boolean granted(Context context, String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean waitToSettle(long now, long settledAt, boolean binding) {
        return !binding && now < settledAt;
    }

    static long startWait(List<Long> starts, long now) {
        int recent = 0;
        long oldest = 0;
        for (long at : starts) {
            if (now - at < STARTS_WINDOW_MS) {
                if (recent == 0) {
                    oldest = at;
                }
                recent++;
            }
        }
        return recent < MAX_STARTS ? 0 : oldest + STARTS_WINDOW_MS - now;
    }

    static final class PhoneLink {
        final int profiles;
        final Set<String> devices;

        PhoneLink(int profiles, Set<String> devices) {
            this.profiles = profiles;
            this.devices = devices == null ? null : Collections.unmodifiableSet(new TreeSet<>(devices));
        }

        static boolean joined(PhoneLink before, PhoneLink now) {
            return before != null && now != null && before.devices != null && now.devices != null
                    && !before.devices.containsAll(now.devices);
        }

        String words() {
            return profileWords() + ", connected " + deviceWords();
        }

        private String profileWords() {
            if (profiles < 0) {
                return "?";
            }
            boolean calls = (profiles & LINK_CALLS) != 0;
            boolean audio = (profiles & LINK_AUDIO) != 0;
            return calls && audio ? "calls+audio" : calls ? "calls" : audio ? "audio" : "none";
        }

        private String deviceWords() {
            if (devices == null) {
                return "?";
            }
            if (devices.isEmpty()) {
                return "none";
            }
            StringBuilder words = new StringBuilder();
            for (String address : devices) {
                if (words.length() > 0) {
                    words.append(' ');
                }
                words.append(SmartButtonAd.shortId(address));
            }
            return words.toString();
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof PhoneLink)) {
                return false;
            }
            PhoneLink that = (PhoneLink) other;
            return profiles == that.profiles && Objects.equals(devices, that.devices);
        }

        @Override
        public int hashCode() {
            return 31 * profiles + Objects.hashCode(devices);
        }
    }

    public void setEnabled(boolean on) {
        enabled = on;
        if (!on) {
            bindListener = null;
        }
        bt.post(() -> {
            if (!on) {
                if (binding) {
                    stopBinding();
                }
                if (link != null) {
                    link.close("turned off");
                }
                dropBoosts();
            }
            BlackBox.noteImportant("灵动贴、X旋钮" + (on ? "：开启" : "：关闭（不扫描、不连接）"));
            ensureScan();
        });
    }

    public boolean enabled() {
        return enabled;
    }

    public void refresh() {
        bound = loadBound();
        bt.post(() -> {
            if (!scanning && !startPending) {
                ensureScan();
            }
        });
    }

    public void userExits() {
        exited = true;
        stopIntentScan();
        bt.post(() -> {
            if (binding) {
                stopBinding();
            }
            if (link != null) {
                link.close("user exit");
            }
            dropBoosts();
            ensureScan();
        });
    }

    public void resumeAfterExit() {
        bt.post(() -> {
            exited = false;
            ensureScan();
        });
    }

    public void park() {
        bt.post(() -> {
            if (parked) {
                return;
            }
            parked = true;
            if (link != null) {
                link.close("parked");
            }
            dropBoosts();
            ensureScan();
            if (!bound.isEmpty()) {
                BlackBox.note("灵动贴：停车（人不在车上），放开蓝牙");
            }
        });
    }

    public void screenLit() {
        bt.post(() -> {
            if (parked) {
                parked = false;
                wokeAt = SystemClock.elapsedRealtime();
            }
            ensureScan();
        });
    }

    public void headUnitWoke() {
        bt.post(() -> {
            long now = SystemClock.elapsedRealtime();
            settledAt = now + SETTLE_MS;
            if (!parked) {
                wokeAt = now;
            }
            bluetoothRestarted();
            ensureScan();
        });
    }

    public void startBinding(BindListener listener) {
        bindListener = listener;
        bt.post(() -> {
            bindKind = null;
            binding = true;
            bindUntil = SystemClock.elapsedRealtime() + BIND_WINDOW_MS;
            bindFailures = 0;
            bt.removeCallbacks(bindTimeout);
            bt.postDelayed(bindTimeout, BIND_WINDOW_MS);
            BlackBox.noteImportant("灵动贴、X旋钮：开始绑定（" + BIND_WINDOW_MS / 1000 + " 秒）");
            ensureScan();
        });
    }

    public void cancelBinding() {
        bindListener = null;
        bt.post(() -> {
            if (!binding) {
                return;
            }
            BlackBox.note("灵动贴、X旋钮：不绑了");
            stopBinding();
            if (link != null && link.binding && !link.wasReady()) {
                link.close("binding cancelled");
            }
        });
    }

    public void addChangeListener(Runnable listener) {
        if (!changeListeners.contains(listener)) {
            changeListeners.add(listener);
        }
    }

    public void removeChangeListener(Runnable listener) {
        changeListeners.remove(listener);
    }

    public void forget(Accessory kind, String address) {
        new AppConfig(app).removeAccessory(kind, address);
        bound = loadBound();
        BlackBox.noteImportant((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "：删除");
        bt.post(() -> {
            state.edit().remove(counterKey(address)).remove(batteryKey(address)).remove(batteryAtKey(address))
                    .remove(versionKey(address)).remove(serialKey(address)).remove(RETIRED_BATTERY_TRY + address)
                    .remove(KnobMode.currentKey(address)).apply();
            lastPress.remove(address);
            boostUntil.remove(address);
            if (link != null && link.address.equals(address)) {
                link.close("forgotten");
            }
            ensureScan();
        });
        synchronized (pressed) {
            pressed.remove(address);
        }
        publishChange();
    }

    public int battery(String address) {
        return state.getInt(batteryKey(address), -1);
    }

    public String version(String address) {
        return state.getString(versionKey(address), null);
    }

    public String serial(String address) {
        return state.getString(serialKey(address), null);
    }

    public Listen listen() {
        return listen;
    }

    public String listenDetail() {
        return listenDetail;
    }

    public boolean binding() {
        return binding;
    }

    public String connecting() {
        return connecting;
    }

    public long heardAgoMs() {
        long at = heardAt;
        return at == 0 ? -1 : SystemClock.elapsedRealtime() - at;
    }

    public long packets() {
        return packets;
    }

    public int failures() {
        return failures;
    }

    public int gattReplaced() {
        return gattReplaced;
    }

    public int throttled() {
        return throttled;
    }

    public long batteryReadAt(String address) {
        return state.getLong(batteryAtKey(address), 0);
    }

    public Pressed pressed(String address) {
        synchronized (pressed) {
            return pressed.get(address);
        }
    }

    private Map<String, Accessory> loadBound() {
        AppConfig config = new AppConfig(app);
        Map<String, Accessory> out = new HashMap<>();
        for (Accessory kind : Accessory.values()) {
            for (String address : config.getAccessories(kind)) {
                out.put(address, kind);
            }
        }
        return Collections.unmodifiableMap(out);
    }

    private int boundCount(Accessory kind) {
        int n = 0;
        for (Accessory k : bound.values()) {
            if (k == kind) {
                n++;
            }
        }
        return n;
    }

    private Set<String> wantedNames() {
        return namesTS(bound.values(), enabled, binding);
    }

    static Set<String> namesTS(java.util.Collection<Accessory> boundKinds, boolean on, boolean binding) {
        Set<String> names = new TreeSet<>();
        for (Accessory kind : Accessory.values()) {
            if (on && (binding || boundKinds.contains(kind))) {
                names.add(kind.bleName);
            }
        }
        return names;
    }

    private void forgetRetiredState() {
        SharedPreferences.Editor editor = null;
        for (String key : state.getAll().keySet()) {
            if (key.startsWith(RETIRED_BATTERY_TRY)) {
                if (editor == null) {
                    editor = state.edit();
                }
                editor.remove(key);
            }
        }
        if (editor != null) {
            editor.apply();
        }
    }

    private Listen whyNotScan() {
        if (!enabled) {
            return Listen.DISABLED;
        }
        if (exited) {
            return Listen.EXITED;
        }
        if (parked) {
            return Listen.PARKED;
        }
        if (wantedNames().isEmpty()) {
            return Listen.IDLE;
        }
        if (link != null && link.pausesScan) {
            return Listen.CONNECTING;
        }
        return null;
    }

    private void ensureScan() {
        Listen not = whyNotScan();
        if (not != null) {
            stopScan();
            note(not, "");
            return;
        }
        if (scanning && !wantedNames().equals(scanNames)) {
            BlackBox.note("灵动贴、X旋钮：要找的变了（" + String.join(", ", scanNames) + " → "
                    + String.join(", ", wantedNames()) + "），重开扫描");
            stopScan();
        }
        if (!scanning && !startPending) {
            startScan();
        }
    }

    private void startScan() {
        bt.removeCallbacks(retry);
        if (adapter == null || scanIntent == null) {
            note(Listen.NO_BLUETOOTH, adapter == null ? "" : "no PendingIntent");
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (waitToSettle(now, settledAt, binding)) {
            note(Listen.SETTLING, "");
            bt.postDelayed(retry, settledAt - now);
            return;
        }
        if (!bluetoothOn()) {
            bluetoothRestarted();
            if (ScreenState.dark()) {
                if (listen != Listen.BLUETOOTH_OFF || !DARK.equals(listenDetail)) {
                    if (!bound.isEmpty()) {
                        BlackBox.note("灵动贴：屏幕黑着、蓝牙关了，停下，亮屏再看");
                    }
                }
                note(Listen.BLUETOOTH_OFF, DARK);
                return;
            }
            note(Listen.BLUETOOTH_OFF, "");
            bt.postDelayed(retry, RETRY_MS);
            return;
        }
        if (bluetoothOnSince == 0) {
            bluetoothOnSince = now;
        }
        if (!canScan(app)) {
            note(Listen.NO_PERMISSION, "");
            bt.postDelayed(retry, RETRY_MS);
            return;
        }
        long wait = startWait(new ArrayList<>(starts), now);
        if (wait > 0) {
            throttled = throttled + 1;
            note(Listen.THROTTLED, wait + " ms");
            bt.postDelayed(retry, wait);
            return;
        }
        if (gattStale) {
            gattStale = false;
            refreshGatt();
        }
        stopIntentScan();
        maybeScanning = false;
        startPending = true;
        int generation = scanGeneration;
        note(Listen.STARTING, "");
        bt.postDelayed(() -> startNow(generation), START_DELAY_MS);
    }

    private void startNow(int generation) {
        if (generation != scanGeneration || !startPending) {
            return;
        }
        startPending = false;
        if (whyNotScan() != null) {
            ensureScan();
            return;
        }
        BluetoothLeScanner s = scanner();
        if (s == null) {
            listenFailed("no scanner");
            return;
        }
        long now = SystemClock.elapsedRealtime();
        starts.addLast(now);
        while (starts.size() > MAX_STARTS) {
            starts.pollFirst();
        }
        maybeScanning = true;
        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .setLegacy(true)
                .setReportDelay(0)
                .build();
        Set<String> names = wantedNames();
        List<ScanFilter> filters = new ArrayList<>();
        for (String name : names) {
            filters.add(new ScanFilter.Builder().setDeviceName(name).build());
        }
        int result;
        try {
            result = s.startScan(filters, settings, scanIntent);
        } catch (RuntimeException e) {
            listenFailed("startScan: " + e);
            return;
        }
        if (result != 0) {
            listenFailed("startScan returned " + result);
            return;
        }
        scanning = true;
        scanNames = names;
        phoneSeen = readPhoneLink();
        discoveringSeen = discovering();
        if (failures > 0) {
            BlackBox.note("灵动贴：扫描开起来了（之前起不来 " + failures + " 次）");
            failures = 0;
            gattNote = "";
        }
        note(Listen.LISTENING, "");
        if (wokeAt != 0) {
            BlackBox.note("灵动贴：车机醒来（或人回来）" + seconds(now - wokeAt) + " 秒开始听；看到蓝牙开着 " + seconds(now - bluetoothOnSince)
                    + " 秒；phone " + phoneSeen.words() + ", " + ScanProbe.scanFacts(app, adapter));
            wokeAt = 0;
        } else {
            BlackBox.note("灵动贴：开始听；phone " + phoneSeen.words());
        }
        bt.postDelayed(watch, WATCH_MS);
        bt.postDelayed(renew, RENEW_MS);
    }

    private void stopScan() {
        scanGeneration++;
        startPending = false;
        bt.removeCallbacks(retry);
        bt.removeCallbacks(watch);
        bt.removeCallbacks(relisten);
        bt.removeCallbacks(renew);
        if (maybeScanning) {
            stopIntentScan();
            maybeScanning = false;
        }
        scanning = false;
        scanNames = Collections.emptySet();
    }

    private void stopIntentScan() {
        BluetoothLeScanner s = scanner();
        if (s == null || scanIntent == null) {
            return;
        }
        try {
            s.stopScan(scanIntent);
        } catch (RuntimeException ignored) {
        }
    }

    private BluetoothLeScanner scanner() {
        try {
            return adapter == null ? null : adapter.getBluetoothLeScanner();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private final Runnable retry = this::ensureScan;

    private final Runnable watch = this::watchBluetooth;

    private void watchBluetooth() {
        if (!scanning) {
            return;
        }
        if (!bluetoothOn()) {
            BlackBox.note("灵动贴：蓝牙关了，扫描停下，开了再开");
            bluetoothRestarted();
            stopScan();
            if (link != null) {
                link.close("Bluetooth off");
            }
            ensureScan();
            return;
        }
        PhoneLink phone = readPhoneLink();
        if (!phone.equals(phoneSeen)) {
            boolean joined = PhoneLink.joined(phoneSeen, phone);
            BlackBox.note("灵动贴：手机蓝牙 " + (phoneSeen == null ? "?" : phoneSeen.words()) + " → " + phone.words()
                    + (joined ? "；连上了（连之前会取消蓝牙搜索），" + DISCOVERY_SETTLE_MS + " 毫秒后重开扫描" : ""));
            phoneSeen = phone;
            if (joined) {
                discoveryStopped();
            }
        }
        boolean searching = discovering();
        if (searching != discoveringSeen) {
            discoveringSeen = searching;
            BlackBox.note(searching ? "灵动贴：车机开始搜索蓝牙"
                    : "灵动贴：车机的蓝牙搜索停了，" + DISCOVERY_SETTLE_MS + " 毫秒后重开扫描");
            if (!searching) {
                discoveryStopped();
            }
        }
        bt.postDelayed(watch, WATCH_MS);
    }

    private void discoveryStopped() {
        bt.removeCallbacks(relisten);
        bt.postDelayed(relisten, DISCOVERY_SETTLE_MS);
    }

    public boolean discovering() {
        try {
            return adapter != null && adapter.isDiscovering();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private final Runnable relisten = () -> {
        if (scanning) {
            stopScan();
            ensureScan();
        }
    };

    private final Runnable renew = () -> {
        if (scanning) {
            BlackBox.note("灵动贴：扫描开满 " + RENEW_MS / 60_000L + " 分钟，重开一次（安卓开满 30 分钟会降级）");
            stopScan();
            ensureScan();
        }
    };

    private PhoneLink readPhoneLink() {
        if (adapter == null || !canConnect(app)) {
            return new PhoneLink(-1, null);
        }
        return new PhoneLink(phoneProfiles(), ScanProbe.connectedNotLe(adapter));
    }

    private int phoneProfiles() {
        try {
            int links = 0;
            if (adapter.getProfileConnectionState(PROFILE_HEADSET_CLIENT) == BluetoothAdapter.STATE_CONNECTED) {
                links |= LINK_CALLS;
            }
            if (adapter.getProfileConnectionState(PROFILE_A2DP_SINK) == BluetoothAdapter.STATE_CONNECTED) {
                links |= LINK_AUDIO;
            }
            return links;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private void bluetoothRestarted() {
        bluetoothOnSince = 0;
        gattStale = true;
    }

    private boolean refreshGatt() {
        StaleGatt.Result gatt = StaleGatt.replaceIfDead(adapter);
        if (!gatt.text.equals(gattNote)) {
            gattNote = gatt.text;
            BlackBox.note("灵动贴：容器手里的 GATT 服务：" + gatt.text);
        }
        if (gatt.replaced) {
            gattReplaced = gattReplaced + 1;
        }
        return gatt.replaced;
    }

    private void listenFailed(String detail) {
        scanning = false;
        startPending = false;
        note(Listen.FAILED, detail);
        failures = failures + 1;
        if (failures == 1) {
            BlackBox.note("灵动贴：扫描起不来（" + detail + "），每 " + RETRY_MS / 1000 + " 秒再试；蓝牙 " + stateName(adapterState())
                    + "；" + ScanProbe.gattFacts(adapter));
            for (String line : ScanProbe.bluetoothLog()) {
                BlackBox.note("灵动贴现场：" + line);
            }
        }
        boolean replaced = refreshGatt();
        bt.removeCallbacks(retry);
        bt.postDelayed(retry, replaced ? 0 : RETRY_MS);
    }

    private static String seconds(long ms) {
        return String.format(Locale.US, "%.1f", ms / 1000f);
    }

    private int adapterState() {
        try {
            return adapter.getState();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static String stateName(int state) {
        switch (state) {
            case BluetoothAdapter.STATE_OFF:
                return "off";
            case BluetoothAdapter.STATE_TURNING_ON:
                return "turning on";
            case BluetoothAdapter.STATE_ON:
                return "on";
            case BluetoothAdapter.STATE_TURNING_OFF:
                return "turning off";
            default:
                return String.valueOf(state);
        }
    }

    private void note(Listen now, String detail) {
        if (listen != now) {
            AppLog.i(TAG, "listen: " + listen + " -> " + now + (detail.isEmpty() ? "" : " (" + detail + ")"));
        }
        listen = now;
        listenDetail = detail;
    }

    void onScanIntent(Intent intent) {
        int error;
        List<ScanResult> results;
        try {
            error = intent.getIntExtra(BluetoothLeScanner.EXTRA_ERROR_CODE, 0);
            results = resultsOf(intent);
        } catch (RuntimeException e) {
            AppLog.w(TAG, "scan intent unreadable: " + e);
            return;
        }
        long at = SystemClock.elapsedRealtime();
        bt.post(() -> onScanResults(error, results, at));
    }

    @SuppressWarnings("deprecation")
    private static List<ScanResult> resultsOf(Intent intent) {
        List<ScanResult> list = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? intent.getParcelableArrayListExtra(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT, ScanResult.class)
                : intent.getParcelableArrayListExtra(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT);
        return list == null ? Collections.emptyList() : list;
    }

    private void onScanResults(int error, List<ScanResult> results, long at) {
        Listen not = whyNotScan();
        if (not != null && not != Listen.CONNECTING) {
            maybeScanning = true;
            stopScan();
            return;
        }
        if (error > 0) {
            if (scanning) {
                listenFailed("scan failed " + error);
            }
            return;
        }
        for (ScanResult result : results) {
            packets = packets + 1;
            heardAt = at;
            offer(result);
        }
    }

    private void offer(ScanResult result) {
        String address;
        byte[] raw;
        String name;
        try {
            address = result.getDevice().getAddress();
            ScanRecord record = result.getScanRecord();
            raw = record == null ? null : record.getBytes();
            name = record == null ? null : record.getDeviceName();
        } catch (RuntimeException e) {
            return;
        }
        Accessory boundKind = bound.get(address);
        Accessory kind = boundKind != null ? boundKind : Accessory.ofName(name);
        if (kind == null || !enabled) {
            return;
        }
        SmartButtonAd.Advert ad = SmartButtonAd.parse(raw, kind);
        if (ad == null) {
            if (unreadable.add(address)) {
                BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "：广播认不出，不算（"
                        + SmartButtonAd.hex(raw == null || raw.length <= 31 ? raw : Arrays.copyOf(raw, 31)) + "）");
            }
            return;
        }
        if (boundKind != null) {
            onAdvert(address, kind, ad);
        } else if (binding) {
            onUnbound(address, kind, ad);
        }
    }

    private void onAdvert(String address, Accessory kind, SmartButtonAd.Advert ad) {
        boolean changed = ad.battery >= 0 && keepBattery(address, ad.battery);
        changed |= keepVersion(address, ad.version);
        int last = state.getInt(counterKey(address), -1);
        if (!SmartButtonAd.isNew(ad.counter, last)) {
            if (changed) {
                publishChange();
            }
            return;
        }
        state.edit().putInt(counterKey(address), ad.counter).apply();
        if (changed) {
            publishChange();
        }
        if (binding) {
            if (ad.gesture == kind.connectGesture) {
                BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "：正在绑定，长按的是绑过的这一台");
                endBinding(BindResult.ALREADY_BOUND, address, kind);
            } else {
                BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "：正在绑定，绑过的按了不做");
            }
            return;
        }
        boolean waking = boosting(address) && kind.hasAction(ad.gesture)
                && (link == null || !link.address.equals(address));
        if (waking) {
            BlackBox.note("X旋钮 " + SmartButtonAd.shortId(address) + "：先连上，这一下不做");
        } else {
            ButtonLink l = link;
            boolean linked = l != null && l.address.equals(address) && l.isReady();
            press(address, kind, ad.gesture, ad.steps, linked ? 0 : KnobFeel.missed(ad.counter, last), false);
        }
        if (waking || ad.gesture == kind.connectGesture) {
            connect(address, kind);
        }
    }

    private void onUnbound(String address, Accessory kind, SmartButtonAd.Advert ad) {
        if (ad.gesture != kind.connectGesture) {
            return;
        }
        if (link != null && (link.address.equals(address) || !link.isReady())) {
            return;
        }
        if (boundCount(kind) >= MAX_BOUND) {
            endBinding(BindResult.FULL, address, kind);
            return;
        }
        if (link != null) {
            link.close("another accessory long-pressed");
        }
        if (!canConnect(app)) {
            BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "：绑定，长按了，没有连接权限");
            return;
        }
        BlackBox.noteImportant((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "：绑定，长按了，连它");
        bindKind = kind;
        open(new ButtonLink(app, bt, adapter, address, kind, true, linkListener));
        main.post(() -> {
            BindListener l = bindListener;
            if (l != null) {
                l.onConnecting(true, kind);
            }
        });
    }

    private void press(String address, Accessory kind, int gesture, int steps, int missed, boolean viaNotification) {
        long now = SystemClock.elapsedRealtime();
        Last prev = lastPress.get(address);
        if (prev != null && SmartButtonAd.samePress(prev.gesture, prev.viaNotification, prev.at, gesture, viaNotification, now)) {
            BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "：同一下又从" + (viaNotification ? "通知" : "广播")
                    + "来了一遍（晚 " + (now - prev.at) + " 毫秒），只算一次");
            return;
        }
        lastPress.put(address, new Last(gesture, viaNotification, now));
        synchronized (pressed) {
            Pressed old = pressed.get(address);
            pressed.put(address, new Pressed(old == null ? 1 : old.count + 1, System.currentTimeMillis(), gesture,
                    viaNotification));
        }
        if (kind == Accessory.KNOB && gesture == SmartButtonAd.RELEASE) {
            boost(address);
        }
        int felt = steps;
        if (kind == Accessory.KNOB && Accessory.isTurn(gesture)) {
            felt = Math.abs(feel.feelTS(address, gesture == SmartButtonAd.CLOCKWISE ? 1 : -1, steps, missed, now));
        } else if (kind == Accessory.KNOB) {
            feel.forget(address);
        }
        if (kind.hasAction(gesture)) {
            int turned = felt;
            main.post(() -> act(address, kind, gesture, steps, turned));
        } else if (gesture == 0) {
            BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "：按了，按法认不出" + (viaNotification ? "（通知）" : ""));
        }
    }

    private void act(String address, Accessory kind, int gesture, int received, int steps) {
        if (!enabled || UserExit.isExited(app)) {
            return;
        }
        AppConfig config = new AppConfig(app);
        if (!config.getAccessories(kind).contains(address)) {
            return;
        }
        boolean exclusive = kind == Accessory.KNOB && config.isKnobExclusive(address);
        KnobTurn turn = kind == Accessory.KNOB && Accessory.isTurn(gesture) ? config.getKnobTurn(address) : null;
        ButtonAction action = ButtonAction.fromKey(config.getAccessoryAction(kind, address, gesture));
        String target = exclusive ? "exclusive" : turn != null ? turn.key : action.key;
        BlackBox.noteImportant((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "："
                + (gesture == SmartButtonAd.DOUBLE ? "双击" : gesture == SmartButtonAd.CLOCKWISE ? "正转"
                : gesture == SmartButtonAd.ANTICLOCKWISE ? "反转" : "单击")
                + (Accessory.isTurn(gesture) ? " " + steps + " 格" + (steps != received ? "（收到 " + received + " 格）" : "") : "")
                + " → " + target);
        if (exclusive) {
            KnobMode.press(app, address, gesture, steps);
        } else if (turn != null) {
            turn.runTS(app, gesture == SmartButtonAd.CLOCKWISE ? steps : -steps, null);
        } else {
            ButtonActions.perform(app, action, CameraKeeper.Why.BUTTON, steps);
        }
    }

    private void connect(String address, Accessory kind) {
        if (adapter == null || !canConnect(app)) {
            BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "：长按了，没有连接权限，不连");
            return;
        }
        if (link != null) {
            if (link.address.equals(address)) {
                return;
            }
            if (!link.isReady()) {
                BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "：长按了，正在连另一台，这次不连");
                return;
            }
            link.close("another accessory long-pressed");
        }
        BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(address) + "：长按了，连它");
        open(new ButtonLink(app, bt, adapter, address, kind, false, linkListener));
    }

    private final Runnable boostEnd = this::endBoosts;
    private final Runnable tintCheck = this::checkTint;

    private void boost(String address) {
        boostUntil.put(address, SystemClock.elapsedRealtime() + BOOST_MS);
        scheduleBoostEnd();
        publishChange();
        BlackBox.note("X旋钮 " + SmartButtonAd.shortId(address) + "：长按，" + BOOST_MS / 60_000 + " 分钟");
        ButtonLink l = link;
        if (l != null && l.address.equals(address) && l.isReady()) {
            applyBoost(l);
        }
    }

    private boolean boosting(String address) {
        Long until = boostUntil.get(address);
        return until != null && until > SystemClock.elapsedRealtime();
    }

    private void applyBoost(ButtonLink l) {
        l.boost(true, CarMoves.glow());
        bt.removeCallbacks(tintCheck);
        bt.postDelayed(tintCheck, TINT_CHECK_MS);
    }

    private void checkTint() {
        ButtonLink l = link;
        if (l != null && l.isReady() && l.boosted && boosting(l.address)) {
            l.tint(CarMoves.glow());
            bt.postDelayed(tintCheck, TINT_CHECK_MS);
        }
    }

    private void scheduleBoostEnd() {
        bt.removeCallbacks(boostEnd);
        long next = Long.MAX_VALUE;
        for (long until : boostUntil.values()) {
            next = Math.min(next, until);
        }
        if (next != Long.MAX_VALUE) {
            bt.postDelayed(boostEnd, Math.max(0L, next - SystemClock.elapsedRealtime()));
        }
    }

    private void endBoosts() {
        long now = SystemClock.elapsedRealtime();
        Iterator<Map.Entry<String, Long>> it = boostUntil.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Long> entry = it.next();
            if (entry.getValue() > now) {
                continue;
            }
            it.remove();
            ButtonLink l = link;
            if (l != null && l.address.equals(entry.getKey())) {
                l.boost(false, -1);
            }
            BlackBox.note("X旋钮 " + SmartButtonAd.shortId(entry.getKey()) + "：" + BOOST_MS / 60_000 + " 分钟到了");
            publishChange();
        }
        scheduleBoostEnd();
    }

    public long boostEndsAt(String address) {
        Long until = boostUntil.get(address);
        long now = SystemClock.elapsedRealtime();
        return until == null || until <= now ? 0L : System.currentTimeMillis() + (until - now);
    }

    public KnobTurn knobCurrent(String address) {
        return KnobMode.current(state, address, new AppConfig(app).getKnobHome(address));
    }

    private void dropBoosts() {
        boostUntil.clear();
        bt.removeCallbacks(boostEnd);
        bt.removeCallbacks(tintCheck);
    }

    private void open(ButtonLink l) {
        link = l;
        connecting = l.address;
        l.start();
    }

    private final ButtonLink.Listener linkListener = new ButtonLink.Listener() {
        @Override
        public void attempt(ButtonLink l, int n) {
            if (link != l || n < 2 || l.pausesScan) {
                return;
            }
            l.pausesScan = true;
            Accessory kind = l.kind;
            BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(l.address) + "：第 " + n + " 次连，先停扫描");
            ensureScan();
        }

        @Override
        public void ready(ButtonLink l) {
            if (link != l) {
                return;
            }
            l.pausesScan = false;
            ensureScan();
            Accessory kind = l.kind;
            if (!l.binding) {
                BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(l.address) + "：连好了（第 " + l.attempts + " 次，"
                        + seconds(l.ageMs()) + " 秒）");
                if (boosting(l.address)) {
                    applyBoost(l);
                }
                return;
            }
            if (boundCount(kind) >= MAX_BOUND) {
                endBinding(BindResult.FULL, l.address, kind);
                l.close("already " + MAX_BOUND + " bound");
                return;
            }
            new AppConfig(app).addAccessory(kind, l.address);
            bound = loadBound();
            BlackBox.noteImportant((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(l.address) + "：绑好了（第 " + l.attempts + " 次连上，"
                    + seconds(l.ageMs()) + " 秒）");
            endBinding(BindResult.BOUND, l.address, kind);
            publishChange();
            if (kind == Accessory.KNOB) {
                boost(l.address);
            }
        }

        @Override
        public void reply(ButtonLink l, SmartButtonAd.Reply r, byte[] raw) {
            if (link != l) {
                return;
            }
            String id = SmartButtonAd.shortId(l.address);
            Accessory kind = l.kind;
            if (r.version != null) {
                BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + id + "：固件版本 " + r.version);
                if (keepVersion(l.address, r.version)) {
                    publishChange();
                }
            } else if (r.serial != null) {
                BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + id + "：序列号 " + r.serial);
                if (keepSerial(l.address, r.serial)) {
                    publishChange();
                }
            } else if (!bound.containsKey(l.address)) {
                BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + id + "：还没绑上，通知 " + SmartButtonAd.hex(raw) + " 不算");
            } else if (binding) {
                BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + id + "：正在绑定，绑过的按了不做");
            } else {
                press(l.address, kind, r.gesture, r.steps, 0, true);
            }
        }

        @Override
        public void battery(ButtonLink l, int percent) {
            if (link != l || !bound.containsKey(l.address)) {
                return;
            }
            BatteryWindow window = batteryWindows.get(l.address);
            if (window == null) {
                window = new BatteryWindow();
                batteryWindows.put(l.address, window);
            }
            int steady = window.add(SystemClock.elapsedRealtime(), percent);
            Accessory kind = l.kind;
            if (keepBattery(l.address, steady)) {
                BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + SmartButtonAd.shortId(l.address) + "：电量 " + steady + "%");
                publishChange();
            }
        }

        @Override
        public void closed(ButtonLink l, String why) {
            if (link != l) {
                return;
            }
            link = null;
            connecting = null;
            batteryWindows.remove(l.address);
            String id = SmartButtonAd.shortId(l.address);
            Accessory kind = l.kind;
            if (l.everConnected && bound.containsKey(l.address)) {
                state.edit().remove(counterKey(l.address)).apply();
            }
            BlackBox.note((kind == Accessory.KNOB ? "X旋钮 " : "灵动贴 ") + id + "：" + (l.wasReady() ? "断开（" : "没连好（") + why + "，连了 " + l.attempts + " 次）");
            if (l.binding && !bound.containsKey(l.address) && binding) {
                bindFailures = bindFailures + 1;
                if (SystemClock.elapsedRealtime() >= bindUntil) {
                    endBinding(BindResult.CONNECT_FAILED, l.address, kind);
                } else {
                    main.post(() -> {
                        BindListener listener = bindListener;
                        if (listener != null) {
                            listener.onConnecting(false, kind);
                        }
                    });
                }
            }
            ensureScan();
            publishChange();
        }
    };

    private final Runnable bindTimeout = this::bindTimeUp;

    private void bindTimeUp() {
        if (!binding) {
            return;
        }
        if (link != null && link.binding && !link.isClosed() && !link.wasReady()) {
            bt.postDelayed(bindTimeout, BIND_RECHECK_MS);
            return;
        }
        endBinding(bindFailures > 0 ? BindResult.CONNECT_FAILED : BindResult.NOT_FOUND, null,
                bindFailures > 0 ? bindKind : null);
    }

    private void endBinding(BindResult result, String address, Accessory kind) {
        if (!binding) {
            return;
        }
        stopBinding();
        BlackBox.noteImportant((kind == Accessory.KNOB ? "X旋钮" : kind == Accessory.BUTTON ? "灵动贴" : "灵动贴、X旋钮")
                + "：绑定结束（" + result + (address == null ? "" : "，" + SmartButtonAd.shortId(address)) + "）");
        main.post(() -> {
            BindListener l = bindListener;
            bindListener = null;
            if (l != null) {
                l.onBindResult(result, address, kind);
            }
        });
    }

    private void stopBinding() {
        binding = false;
        bt.removeCallbacks(bindTimeout);
        ensureScan();
    }

    private boolean keepBattery(String address, int percent) {
        if (state.getInt(batteryKey(address), -1) == percent) {
            return false;
        }
        state.edit().putInt(batteryKey(address), percent).putLong(batteryAtKey(address), System.currentTimeMillis()).apply();
        return true;
    }

    private boolean keepVersion(String address, String version) {
        if (version == null || version.equals(state.getString(versionKey(address), null))) {
            return false;
        }
        state.edit().putString(versionKey(address), version).apply();
        return true;
    }

    private boolean keepSerial(String address, String serial) {
        if (serial == null || serial.isEmpty() || serial.equals(state.getString(serialKey(address), null))) {
            return false;
        }
        state.edit().putString(serialKey(address), serial).apply();
        return true;
    }

    private final BroadcastReceiver adapterState = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (BluetoothAdapter.ACTION_DISCOVERY_STARTED.equals(action)
                    || BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                boolean searching = BluetoothAdapter.ACTION_DISCOVERY_STARTED.equals(action);
                bt.post(() -> {
                    if (!scanning) {
                        return;
                    }
                    discoveringSeen = searching;
                    BlackBox.note(searching ? "灵动贴：车机开始搜索蓝牙（系统通知）"
                            : "灵动贴：车机的蓝牙搜索停了（系统通知），" + DISCOVERY_SETTLE_MS + " 毫秒后重开扫描");
                    if (!searching) {
                        discoveryStopped();
                    }
                });
                return;
            }
            int now = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1);
            bt.post(() -> {
                if (!bound.isEmpty()) {
                    BlackBox.note("灵动贴：蓝牙 " + stateName(now));
                }
                if (now == BluetoothAdapter.STATE_ON) {
                    bluetoothRestarted();
                    stopScan();
                    ensureScan();
                } else if (now == BluetoothAdapter.STATE_TURNING_OFF || now == BluetoothAdapter.STATE_OFF) {
                    bluetoothRestarted();
                    stopScan();
                    if (link != null) {
                        link.close("Bluetooth off");
                    }
                    ensureScan();
                }
            });
        }
    };

    private void publishChange() {
        main.post(() -> {
            for (Runnable listener : new ArrayList<>(changeListeners)) {
                listener.run();
            }
        });
    }

    private static String counterKey(String address) {
        return "counter." + address;
    }

    private static String batteryKey(String address) {
        return "battery." + address;
    }

    private static String batteryAtKey(String address) {
        return "batteryAt." + address;
    }

    private static String versionKey(String address) {
        return "version." + address;
    }

    private static String serialKey(String address) {
        return "serial." + address;
    }
}
