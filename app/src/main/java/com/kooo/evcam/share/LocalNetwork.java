/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.share;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

public final class LocalNetwork {

    public enum Kind {
        HOTSPOT,
        WIFI,
        TETHER,
        OTHER
    }

    public static final class Endpoint {
        public final String interfaceName;
        public final String address;
        public final Kind kind;

        public Endpoint(String interfaceName, String address, Kind kind) {
            this.interfaceName = interfaceName;
            this.address = address;
            this.kind = kind;
        }

        @Override
        public String toString() {
            return String.format(Locale.US, "%s (%s, %s)", address, interfaceName, kind);
        }
    }

    private LocalNetwork() {
    }

    public static Kind classify(String interfaceName) {
        if (interfaceName == null) {
            return Kind.OTHER;
        }
        String name = interfaceName.toLowerCase(Locale.US);
        if (name.startsWith("ap") || name.contains("softap") || name.startsWith("p2p")) {
            return Kind.HOTSPOT;
        }
        if (name.startsWith("wlan") || name.startsWith("wifi")) {
            return Kind.WIFI;
        }
        if (name.startsWith("rndis") || name.startsWith("usb")) {
            return Kind.TETHER;
        }
        return Kind.OTHER;
    }

    static int priority(Kind kind) {
        switch (kind) {
            case HOTSPOT:
                return 0;
            case WIFI:
                return 1;
            case TETHER:
                return 2;
            default:
                return 3;
        }
    }

    public static List<Endpoint> sorted(List<Endpoint> endpoints) {
        List<Endpoint> copy = new ArrayList<>(endpoints);
        Collections.sort(copy, (a, b) -> {
            int byKind = priority(a.kind) - priority(b.kind);
            return byKind != 0 ? byKind : a.interfaceName.compareTo(b.interfaceName);
        });
        return copy;
    }

    public static Endpoint preferred(List<Endpoint> endpoints) {
        List<Endpoint> ordered = sorted(endpoints);
        return ordered.isEmpty() ? null : ordered.get(0);
    }

    public static List<Endpoint> enumerate() {
        List<Endpoint> found = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces == null) {
                return found;
            }
            while (interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();
                if (iface.isLoopback() || !iface.isUp()) {
                    continue;
                }
                Enumeration<InetAddress> addresses = iface.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress()) {
                        continue;
                    }
                    found.add(new Endpoint(iface.getName(),
                            address.getHostAddress(), classify(iface.getName())));
                }
            }
        } catch (Exception e) {
            return found;
        }
        return sorted(found);
    }
}
