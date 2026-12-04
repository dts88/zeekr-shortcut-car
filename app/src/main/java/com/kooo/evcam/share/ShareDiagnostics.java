/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.share;

import android.content.Context;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.List;

public final class ShareDiagnostics {

    private ShareDiagnostics() {
    }

    public static void appendTo(StringBuilder sb, Context context) {
        sb.append("## 发送到手机（局域网）").append('\n');

        List<LocalNetwork.Endpoint> endpoints = LocalNetwork.enumerate();
        if (endpoints.isEmpty()) {
            sb.append("可用 IPv4 地址: 无").append('\n');
            sb.append("说明: 这时扫码一定打不开 —— 两台设备还没有连到同一个局域网里。")
                    .append('\n');
        } else {
            sb.append("可用 IPv4 地址（按优先级，排第一的是默认选用的）:").append('\n');
            for (int i = 0; i < endpoints.size(); i++) {
                LocalNetwork.Endpoint endpoint = endpoints.get(i);
                sb.append(i == 0 ? "  * " : "    ")
                        .append(endpoint.address)
                        .append("  网卡=").append(endpoint.interfaceName)
                        .append("  判定=").append(endpoint.kind)
                        .append('\n');
            }
            sb.append("说明: 车机开热点时能用的是 HOTSPOT 那一条，")
                    .append("车机连手机热点时能用的是 WIFI 那一条。").append('\n');
        }

        sb.append("端口可用性: ").append(probePort()).append('\n');
        sb.append('\n');
    }

    private static String probePort() {
        ServerSocket socket = null;
        try {
            socket = new ServerSocket(0);
            return "可以监听（试分配到 " + socket.getLocalPort() + "，已释放）";
        } catch (IOException e) {
            return "无法监听: " + e.getMessage();
        } catch (SecurityException e) {
            return "被安全策略拒绝: " + e.getMessage();
        } finally {
            if (socket != null) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
            }
        }
    }
}
