/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import android.bluetooth.BluetoothAdapter;
import android.os.IBinder;
import android.os.IInterface;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Predicate;

final class StaleGatt {

    private static final int MAX_DEPTH = 4;
    private static final int MAX_OBJECTS = 200;
    private static final int DESCRIBE_DEPTH = 2;

    private StaleGatt() {
    }

    static final class Result {
        final boolean replaced;
        final String text;

        Result(boolean replaced, String text) {
            this.replaced = replaced;
            this.text = text;
        }
    }

    static Result replaceIfDead(BluetoothAdapter adapter) {
        try {
            Field field = BluetoothAdapter.class.getDeclaredField("mManagerService");
            field.setAccessible(true);
            Object manager = field.get(adapter);
            Method getGatt = Class.forName("android.bluetooth.IBluetoothManager").getMethod("getBluetoothGatt");
            Object held = getGatt.invoke(manager);
            if (held == null) {
                return new Result(false, "none");
            }
            if (alive(held)) {
                return new Result(false, "alive");
            }
            if (!Proxy.isProxyClass(held.getClass())) {
                return new Result(false, "dead, not wrapped (" + held.getClass().getName() + ")");
            }
            Constructor<?> direct = Class.forName("android.bluetooth.IBluetoothManager$Stub$Proxy")
                    .getDeclaredConstructor(IBinder.class);
            direct.setAccessible(true);
            Object fresh = getGatt.invoke(direct.newInstance(((IInterface) manager).asBinder()));
            if (fresh == null) {
                return new Result(false, "dead; the system has none right now");
            }
            if (Proxy.isProxyClass(fresh.getClass())) {
                return new Result(false, "dead; the system's comes wrapped too");
            }
            if (!alive(fresh)) {
                return new Result(false, "dead; the system's is dead too");
            }
            InvocationHandler wrapper = Proxy.getInvocationHandler(held);
            IBinder freshBinder = ((IInterface) fresh).asBinder();
            int targets = swap(wrapper, value -> value.getClass() == fresh.getClass() && !alive(value), fresh);
            int binders = swap(wrapper,
                    value -> value.getClass() == freshBinder.getClass() && !((IBinder) value).pingBinder(), freshBinder);
            if (targets + binders == 0) {
                return new Result(false, "dead; nothing to replace in " + describe(wrapper, DESCRIBE_DEPTH));
            }
            return new Result(true, "dead; replaced " + targets + " service(s), " + binders + " binder(s); now "
                    + (alive(getGatt.invoke(manager)) ? "alive" : "still dead"));
        } catch (Throwable e) {
            return new Result(false, "can't look (" + e + ")");
        }
    }

    private static boolean alive(Object service) {
        return ((IInterface) service).asBinder().pingBinder();
    }

    static int swap(Object root, Predicate<Object> stale, Object fresh) {
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        return walk(root, family(root.getClass()), stale, fresh, seen, MAX_DEPTH);
    }

    private static int walk(Object node, String family, Predicate<Object> stale, Object fresh, Set<Object> seen, int depth) {
        if (depth == 0 || seen.size() >= MAX_OBJECTS || !seen.add(node)) {
            return 0;
        }
        int swapped = 0;
        for (Class<?> type = node.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(node);
                    if (value == null) {
                        continue;
                    }
                    if (stale.test(value)) {
                        field.set(node, fresh);
                        swapped++;
                    } else if (value.getClass().getName().startsWith(family)) {
                        swapped += walk(value, family, stale, fresh, seen, depth - 1);
                    }
                } catch (IllegalAccessException | RuntimeException e) {
                }
            }
        }
        return swapped;
    }

    private static String family(Class<?> type) {
        String name = type.getName();
        int first = name.indexOf('.');
        int second = first < 0 ? -1 : name.indexOf('.', first + 1);
        return second < 0 ? name : name.substring(0, second + 1);
    }

    static String describe(Object node, int depth) {
        StringBuilder out = new StringBuilder(node.getClass().getName()).append('{');
        String family = family(node.getClass());
        for (Class<?> type = node.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                    continue;
                }
                out.append(field.getName()).append('=');
                try {
                    field.setAccessible(true);
                    Object value = field.get(node);
                    if (value == null) {
                        out.append("null");
                    } else if (depth > 1 && value != node && value.getClass().getName().startsWith(family)) {
                        out.append(describe(value, depth - 1));
                    } else {
                        out.append(value.getClass().getName());
                    }
                } catch (IllegalAccessException | RuntimeException e) {
                    out.append('?');
                }
                out.append(' ');
            }
        }
        return out.append('}').toString();
    }
}
