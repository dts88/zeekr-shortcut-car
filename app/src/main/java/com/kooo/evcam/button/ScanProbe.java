/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.location.LocationManager;
import android.os.IBinder;
import android.os.IInterface;
import android.view.Display;

import com.kooo.evcam.camera.LogcatNoise;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

final class ScanProbe {

    private static final int LOG_READ_LINES = 4000;
    private static final int LOG_KEEP_LINES = 20;

    private ScanProbe() {
    }

    static String gattFacts(BluetoothAdapter adapter) {
        return "GATT via adapter: " + viaAdapter(adapter) + "; via service manager: " + viaServiceManager();
    }

    static String scanFacts(Context context, BluetoothAdapter adapter) {
        return "location " + location(context) + ", displays on " + displaysOn(context) + ", " + links(adapter)
                + ", filter offload " + filterOffload(adapter);
    }

    private static String filterOffload(BluetoothAdapter adapter) {
        try {
            return String.valueOf(adapter.isOffloadedFilteringSupported());
        } catch (Throwable e) {
            return "? (" + e + ")";
        }
    }

    private static String location(Context context) {
        try {
            return context.getSystemService(LocationManager.class).isLocationEnabled() ? "on" : "off";
        } catch (Throwable e) {
            return "? (" + e + ")";
        }
    }

    private static String displaysOn(Context context) {
        try {
            Display[] displays = context.getSystemService(DisplayManager.class).getDisplays();
            int on = 0;
            for (Display display : displays) {
                if (display.getState() == Display.STATE_ON) {
                    on++;
                }
            }
            return on + " of " + displays.length;
        } catch (Throwable e) {
            return "? (" + e + ")";
        }
    }

    private static String links(BluetoothAdapter adapter) {
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            return "discovering " + adapter.isDiscovering() + ", connected " + connected(bonded, true).size() + " of " + bonded.size()
                    + " bonded";
        } catch (Throwable e) {
            return "links? (" + e + ")";
        }
    }

    static Set<String> connectedNotLe(BluetoothAdapter adapter) {
        try {
            return connected(adapter.getBondedDevices(), false);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static Set<String> connected(Set<BluetoothDevice> devices, boolean leToo) throws ReflectiveOperationException {
        Method isConnected = BluetoothDevice.class.getMethod("isConnected");
        Set<String> out = new TreeSet<>();
        for (BluetoothDevice device : devices) {
            if ((leToo || device.getType() != BluetoothDevice.DEVICE_TYPE_LE) && Boolean.TRUE.equals(isConnected.invoke(device))) {
                out.add(device.getAddress());
            }
        }
        return out;
    }

    private static String viaAdapter(BluetoothAdapter adapter) {
        try {
            Field field = BluetoothAdapter.class.getDeclaredField("mManagerService");
            field.setAccessible(true);
            return describe(field.get(adapter));
        } catch (Throwable e) {
            return "can't look (" + e + ")";
        }
    }

    private static String viaServiceManager() {
        try {
            Object binder = Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class).invoke(null, "bluetooth_manager");
            if (binder == null) {
                return "no bluetooth_manager";
            }
            return describe(Class.forName("android.bluetooth.IBluetoothManager$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, binder));
        } catch (Throwable e) {
            return "can't look (" + e + ")";
        }
    }

    private static String describe(Object manager) throws ReflectiveOperationException {
        Object gatt = Class.forName("android.bluetooth.IBluetoothManager").getMethod("getBluetoothGatt").invoke(manager);
        if (gatt == null) {
            return "null";
        }
        IBinder binder = ((IInterface) gatt).asBinder();
        return (binder.pingBinder() ? "alive" : "dead") + " (" + gatt.getClass().getName() + ", " + binder.getClass().getName() + ")";
    }

    static List<String> bluetoothLog() {
        List<String> kept = new ArrayList<>();
        java.lang.Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{
                    "logcat", "-d", "-v", "time", "-t", String.valueOf(LOG_READ_LINES)});
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (aboutBluetooth(line)) {
                        kept.add(LogcatNoise.clip(line));
                    }
                }
            }
        } catch (Exception e) {
            kept.add("(logcat unavailable: " + e + ")");
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
        return kept.subList(Math.max(0, kept.size() - LOG_KEEP_LINES), kept.size());
    }

    static boolean aboutBluetooth(String line) {
        return !line.contains("ScanResult")
                && (line.contains("luetooth") || line.contains("Gatt") || line.contains("GATT") || line.contains("registerScanner"));
    }
}
