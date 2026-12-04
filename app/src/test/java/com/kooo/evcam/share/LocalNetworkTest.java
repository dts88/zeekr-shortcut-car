/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.share;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class LocalNetworkTest {

    private static LocalNetwork.Endpoint at(String iface, String ip) {
        return new LocalNetwork.Endpoint(iface, ip, LocalNetwork.classify(iface));
    }

    @Test
    public void hotspotInterfacesAreRecognised() {
        assertEquals(LocalNetwork.Kind.HOTSPOT, LocalNetwork.classify("ap0"));
        assertEquals(LocalNetwork.Kind.HOTSPOT, LocalNetwork.classify("softap0"));
        assertEquals(LocalNetwork.Kind.HOTSPOT, LocalNetwork.classify("p2p-wlan0-0"));
    }

    @Test
    public void wifiClientInterfacesAreRecognised() {
        assertEquals(LocalNetwork.Kind.WIFI, LocalNetwork.classify("wlan0"));
        assertEquals(LocalNetwork.Kind.WIFI, LocalNetwork.classify("wlan1"));
    }

    @Test
    public void usbTetheringIsItsOwnKind() {
        assertEquals(LocalNetwork.Kind.TETHER, LocalNetwork.classify("rndis0"));
        assertEquals(LocalNetwork.Kind.TETHER, LocalNetwork.classify("usb0"));
    }

    @Test
    public void anythingElseIsOther() {
        assertEquals(LocalNetwork.Kind.OTHER, LocalNetwork.classify("eth0"));
        assertEquals(LocalNetwork.Kind.OTHER, LocalNetwork.classify("dummy0"));
        assertEquals(LocalNetwork.Kind.OTHER, LocalNetwork.classify(null));
    }

    @Test
    public void hotspotComesBeforeWifiClient() {
        List<LocalNetwork.Endpoint> found = Arrays.asList(
                at("wlan0", "192.168.1.23"),
                at("ap0", "192.168.43.1"));
        assertEquals("192.168.43.1", LocalNetwork.preferred(found).address);
    }

    @Test
    public void wifiClientIsUsedWhenThereIsNoHotspot() {
        List<LocalNetwork.Endpoint> found = Arrays.asList(
                at("eth0", "10.0.0.5"),
                at("wlan0", "192.168.43.117"));
        assertEquals("192.168.43.117", LocalNetwork.preferred(found).address);
    }

    @Test
    public void sortingKeepsEveryCandidate() {
        List<LocalNetwork.Endpoint> found = Arrays.asList(
                at("eth0", "10.0.0.5"),
                at("wlan0", "192.168.1.23"),
                at("ap0", "192.168.43.1"),
                at("rndis0", "192.168.42.129"));
        List<LocalNetwork.Endpoint> ordered = LocalNetwork.sorted(found);
        assertEquals(4, ordered.size());
        assertEquals(LocalNetwork.Kind.HOTSPOT, ordered.get(0).kind);
        assertEquals(LocalNetwork.Kind.WIFI, ordered.get(1).kind);
        assertEquals(LocalNetwork.Kind.TETHER, ordered.get(2).kind);
        assertEquals(LocalNetwork.Kind.OTHER, ordered.get(3).kind);
    }

    @Test
    public void noAddressesMeansNoPreferredOne() {
        assertNull(LocalNetwork.preferred(new ArrayList<>()));
    }
}
