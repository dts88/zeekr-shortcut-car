/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Handler;
import android.os.SystemClock;

import androidx.annotation.NonNull;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.UUID;

@SuppressWarnings("deprecation")
final class ButtonLink {

    static final long CONNECT_TIMEOUT_MS = 10_000L;
    static final long READY_TIMEOUT_MS = 8_000L;
    static final int MAX_ATTEMPTS = 3;
    static final long RETRY_GAP_MS = 1_000L;
    static final long OP_TIMEOUT_MS = 3_000L;
    static final long BUSY_RETRY_MS = 200L;
    static final int BUSY_TRIES = 3;
    static final long QUERY_GAP_MS = 150L;

    static final UUID NOTIFY = uuid16(0x2a60);
    static final UUID WRITE = uuid16(0x2a70);
    static final UUID BATTERY_LEVEL = uuid16(0x2a19);
    static final UUID CCCD = uuid16(0x2902);
    private static final String LABEL_SUBSCRIBE = "subscribe 0x2A60";

    interface Listener {
        void attempt(ButtonLink link, int n);

        void ready(ButtonLink link);

        void reply(ButtonLink link, SmartButtonAd.Reply reply, byte[] raw);

        void battery(ButtonLink link, int percent);

        void closed(ButtonLink link, String why);
    }

    private static final class Op {
        static final int DESCRIPTOR = 0;
        static final int WRITE = 1;
        static final int READ = 2;

        final String label;
        final int type;
        final long delay;
        final Runnable run;
        boolean started;
        int busyTries;

        Op(String label, int type, long delay, Runnable run) {
            this.label = label;
            this.type = type;
            this.delay = delay;
            this.run = run;
        }
    }

    final String address;
    final Accessory kind;
    boolean boosted;
    private int tint = -1;
    final boolean binding;
    int attempts;
    boolean everConnected;
    boolean pausesScan;

    private final Context app;
    private final Handler bt;
    private final BluetoothAdapter adapter;
    private final Listener listener;
    private final ArrayDeque<Op> ops = new ArrayDeque<>();
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic notifyCh;
    private BluetoothGattCharacteristic writeCh;
    private BluetoothGattCharacteristic batteryCh;
    private Op current;
    private Runnable opTimeout;
    private boolean connected;
    private boolean ready;
    private boolean closed;
    private boolean retryPending;
    private long lastAttemptAt;
    private long startedAt;

    ButtonLink(Context app, Handler bt, BluetoothAdapter adapter, String address, Accessory kind, boolean binding,
               Listener listener) {
        this.app = app;
        this.bt = bt;
        this.adapter = adapter;
        this.address = address;
        this.kind = kind;
        this.binding = binding;
        this.listener = listener;
    }

    boolean isReady() {
        return ready && !closed;
    }

    boolean isClosed() {
        return closed;
    }

    boolean wasReady() {
        return ready;
    }

    long ageMs() {
        return SystemClock.elapsedRealtime() - startedAt;
    }

    void start() {
        startedAt = SystemClock.elapsedRealtime();
        connect();
    }

    void close(String why) {
        if (closed) {
            return;
        }
        closed = true;
        dropGatt();
        listener.closed(this, why);
    }

    private void connect() {
        retryPending = false;
        if (closed) {
            return;
        }
        if (attempts >= MAX_ATTEMPTS) {
            close("not connected after " + attempts + " attempts");
            return;
        }
        dropGatt();
        attempts++;
        lastAttemptAt = SystemClock.elapsedRealtime();
        listener.attempt(this, attempts);
        if (closed) {
            return;
        }
        BluetoothGatt g;
        try {
            g = adapter.getRemoteDevice(address).connectGatt(app, false, callback, BluetoothDevice.TRANSPORT_LE);
        } catch (RuntimeException e) {
            close("connectGatt: " + e);
            return;
        }
        if (g == null) {
            retryOrClose("connectGatt returned null");
            return;
        }
        gatt = g;
        bt.postDelayed(() -> {
            if (gatt == g && !connected && !closed) {
                retryOrClose("not connected in " + CONNECT_TIMEOUT_MS / 1000 + " s");
            }
        }, CONNECT_TIMEOUT_MS);
    }

    private void retryOrClose(String why) {
        if (closed || retryPending) {
            return;
        }
        if (ready || attempts >= MAX_ATTEMPTS) {
            close(why);
            return;
        }
        dropGatt();
        retryPending = true;
        long wait = Math.max(0, lastAttemptAt + RETRY_GAP_MS - SystemClock.elapsedRealtime());
        bt.postDelayed(this::connect, wait);
    }

    private void dropGatt() {
        if (opTimeout != null) {
            bt.removeCallbacks(opTimeout);
            opTimeout = null;
        }
        ops.clear();
        current = null;
        notifyCh = null;
        writeCh = null;
        batteryCh = null;
        connected = false;
        if (gatt != null) {
            try {
                gatt.disconnect();
                gatt.close();
            } catch (RuntimeException ignored) {
            }
            gatt = null;
        }
    }

    private void enqueue(Op op) {
        ops.addLast(op);
        if (current == null) {
            next();
        }
    }

    private void next() {
        if (closed) {
            return;
        }
        current = ops.pollFirst();
        if (current == null) {
            return;
        }
        Op op = current;
        Runnable begin = () -> {
            if (current != op || closed) {
                return;
            }
            op.started = true;
            opTimeout = () -> {
                if (current == op) {
                    close(op.label + ": no answer in " + OP_TIMEOUT_MS / 1000 + " s");
                }
            };
            bt.postDelayed(opTimeout, OP_TIMEOUT_MS);
            op.run.run();
        };
        if (op.delay > 0) {
            bt.postDelayed(begin, op.delay);
        } else {
            begin.run();
        }
    }

    private boolean expecting(int type) {
        return current != null && current.started && current.type == type;
    }

    private void done() {
        if (current == null) {
            return;
        }
        if (opTimeout != null) {
            bt.removeCallbacks(opTimeout);
            opTimeout = null;
        }
        next();
    }

    private void busy() {
        Op op = current;
        if (op == null) {
            return;
        }
        if (op.busyTries < BUSY_TRIES) {
            op.busyTries++;
            bt.postDelayed(() -> {
                if (current == op && !closed) {
                    op.run.run();
                }
            }, BUSY_RETRY_MS);
        } else {
            failed(op.label + ": not queued after " + (BUSY_TRIES + 1) + " tries");
        }
    }

    private void failed(String why) {
        Op op = current;
        if (op != null && op.type == Op.DESCRIPTOR && !ready && notifyCh != null && op.label.equals(LABEL_SUBSCRIBE)) {
            if (opTimeout != null) {
                bt.removeCallbacks(opTimeout);
                opTimeout = null;
            }
            current = null;
            retryOrClose(why);
            return;
        }
        done();
    }

    private void subscribe(BluetoothGattCharacteristic ch) {
        try {
            BluetoothGattDescriptor cccd = ch.getDescriptor(CCCD);
            if (cccd == null) {
                failed("no 0x2902 on " + ch.getUuid());
                return;
            }
            if (!gatt.setCharacteristicNotification(ch, true)) {
                failed("setCharacteristicNotification refused");
                return;
            }
            cccd.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
            if (!gatt.writeDescriptor(cccd)) {
                busy();
            }
        } catch (RuntimeException e) {
            failed("subscribe: " + e);
        }
    }

    private void write(byte[] frame) {
        try {
            int props = writeCh.getProperties();
            writeCh.setWriteType((props & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                    ? BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT : BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
            writeCh.setValue(frame);
            if (!gatt.writeCharacteristic(writeCh)) {
                busy();
            }
        } catch (RuntimeException e) {
            failed("write: " + e);
        }
    }

    private void read(BluetoothGattCharacteristic ch) {
        try {
            if (!gatt.readCharacteristic(ch)) {
                busy();
            }
        } catch (RuntimeException e) {
            failed("read: " + e);
        }
    }

    private void onServices() {
        try {
            for (BluetoothGattService service : gatt.getServices()) {
                if (notifyCh == null) {
                    notifyCh = service.getCharacteristic(NOTIFY);
                }
                if (writeCh == null) {
                    writeCh = service.getCharacteristic(WRITE);
                }
                if (batteryCh == null) {
                    batteryCh = service.getCharacteristic(BATTERY_LEVEL);
                }
            }
        } catch (RuntimeException e) {
            retryOrClose("services: " + e);
            return;
        }
        if (notifyCh == null) {
            close("no 0x2A60: not a smart button");
            return;
        }
        BluetoothGattCharacteristic ch = notifyCh;
        enqueue(new Op(LABEL_SUBSCRIBE, Op.DESCRIPTOR, kind.subscribeDelayMs, () -> subscribe(ch)));
    }

    private void onReady() {
        ready = true;
        listener.ready(this);
        if (closed) {
            return;
        }
        long first = Math.max(QUERY_GAP_MS, kind.firstQueryDelayMs);
        if (kind.serialFirst) {
            askSerial(first);
            askVersion(QUERY_GAP_MS);
            readBattery();
        } else {
            askVersion(first);
            readBattery();
            askSerial(QUERY_GAP_MS);
        }
    }

    void boost(boolean on, int rgb) {
        if (!ready || closed || writeCh == null) {
            return;
        }
        if (on == boosted) {
            if (on) {
                tint(rgb);
            }
            return;
        }
        boosted = on;
        if (on) {
            send("awake", SmartButtonAd.awakeTS(true));
            send("light steady", SmartButtonAd.lightTS(true));
            tint(rgb);
            return;
        }
        send("light off", SmartButtonAd.lightTS(false));
        send("awake off", SmartButtonAd.awakeTS(false));
        if (tint >= 0) {
            tint = -1;
            send("follow off", SmartButtonAd.follow(false));
        }
    }

    void tint(int rgb) {
        if (!boosted || !ready || closed || writeCh == null || rgb == tint || rgb == CarMoves.KEEP_TINT) {
            return;
        }
        tint = rgb;
        if (rgb < 0) {
            send("follow off", SmartButtonAd.follow(false));
            return;
        }
        send("tint", SmartButtonAd.tintTS(rgb));
        send("follow on", SmartButtonAd.follow(true));
    }

    private void send(String label, byte[] frame) {
        enqueue(new Op(label, Op.WRITE, QUERY_GAP_MS, () -> write(frame)));
    }

    private void askVersion(long delay) {
        if (writeCh != null) {
            byte[] ask = SmartButtonAd.askVersion();
            enqueue(new Op("ask version", Op.WRITE, delay, () -> write(ask)));
        }
    }

    private void askSerial(long delay) {
        if (writeCh != null) {
            byte[] ask = SmartButtonAd.askSerial();
            enqueue(new Op("ask serial", Op.WRITE, delay, () -> write(ask)));
        }
    }

    private void readBattery() {
        if (batteryCh != null) {
            BluetoothGattCharacteristic ch = batteryCh;
            enqueue(new Op("subscribe 0x2A19", Op.DESCRIPTOR, 0, () -> subscribe(ch)));
            enqueue(new Op("read 0x2A19", Op.READ, 0, () -> read(ch)));
        }
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            bt.post(() -> {
                if (g != gatt || closed) {
                    return;
                }
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    connected = true;
                    everConnected = true;
                    bt.postDelayed(() -> {
                        if (gatt == g && !ready && !closed) {
                            retryOrClose("connected but not ready in " + READY_TIMEOUT_MS / 1000 + " s");
                        }
                    }, READY_TIMEOUT_MS);
                    try {
                        if (!g.discoverServices()) {
                            retryOrClose("discoverServices refused");
                        }
                    } catch (RuntimeException e) {
                        retryOrClose("discoverServices: " + e);
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    if (ready) {
                        close(String.format(Locale.US, "disconnected (status %d)", status));
                    } else {
                        retryOrClose(String.format(Locale.US, "%s (status %d)",
                                connected ? "dropped before ready" : "not connected", status));
                    }
                }
            });
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt g, int status) {
            bt.post(() -> {
                if (g != gatt || closed) {
                    return;
                }
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    retryOrClose("service discovery failed (status " + status + ")");
                } else {
                    onServices();
                }
            });
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            UUID ch = d.getCharacteristic().getUuid();
            bt.post(() -> {
                if (g != gatt || closed || !expecting(Op.DESCRIPTOR)) {
                    return;
                }
                if (NOTIFY.equals(ch) && !ready) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        done();
                        onReady();
                    } else {
                        failed("0x2A60 not subscribed (status " + status + ")");
                    }
                } else {
                    done();
                }
            });
        }

        @Override
        public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            bt.post(() -> {
                if (g == gatt && !closed && expecting(Op.WRITE)) {
                    done();
                }
            });
        }

        @Override
        public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            read(g, c.getUuid(), c.getValue(), status);
        }

        @Override
        public void onCharacteristicRead(@NonNull BluetoothGatt g, @NonNull BluetoothGattCharacteristic c,
                                         @NonNull byte[] value, int status) {
            read(g, c.getUuid(), value, status);
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            changed(g, c.getUuid(), c.getValue());
        }

        @Override
        public void onCharacteristicChanged(@NonNull BluetoothGatt g, @NonNull BluetoothGattCharacteristic c,
                                            @NonNull byte[] value) {
            changed(g, c.getUuid(), value);
        }
    };

    private void read(BluetoothGatt g, UUID uuid, byte[] value, int status) {
        byte[] copy = value == null ? null : value.clone();
        bt.post(() -> {
            if (g != gatt || closed || !expecting(Op.READ)) {
                return;
            }
            done();
            if (BATTERY_LEVEL.equals(uuid) && status == BluetoothGatt.GATT_SUCCESS && copy != null && copy.length > 0) {
                listener.battery(this, copy[0] & 0xFF);
            }
        });
    }

    private void changed(BluetoothGatt g, UUID uuid, byte[] value) {
        byte[] copy = value == null ? null : value.clone();
        bt.post(() -> {
            if (g != gatt || closed) {
                return;
            }
            if (NOTIFY.equals(uuid)) {
                listener.reply(this, SmartButtonAd.parseNotification(copy), copy);
            } else if (BATTERY_LEVEL.equals(uuid) && copy != null && copy.length > 0) {
                listener.battery(this, copy[0] & 0xFF);
            }
        });
    }

    private static UUID uuid16(int value) {
        return UUID.fromString(String.format(Locale.US, "%08x-0000-1000-8000-00805f9b34fb", value));
    }
}
