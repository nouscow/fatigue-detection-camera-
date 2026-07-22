package com.fatigue.util;

import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * 网络工具类 — 提供网络连通性检测的共享方法。
 *
 * <p>
 * 使用 TCP Socket 连接 DNS 服务器（端口 53）判断网络状态， 避免 ICMP ping 被 Windows 防火墙拦截导致误判。
 * </p>
 *
 * <p>
 * 检测目标：
 * <ul>
 * <li>114.114.114.114:53（国内 DNS）</li>
 * <li>223.5.5.5:53（阿里 DNS，备用）</li>
 * </ul>
 * </p>
 *
 * <p>
 * 【樊】此类供 MainController 和 ModelFileManager 共用，不要重复实现网络检测。
 * </p>
 */
public final class NetworkUtils {

    private static final String DNS_PRIMARY = "114.114.114.114";
    private static final String DNS_BACKUP = "223.5.5.5";
    private static final int DNS_PORT = 53;
    private static final int TIMEOUT_MS = 3000;

    private NetworkUtils() {
    }

    /**
     * 检测当前网络是否可用。 依次尝试连接两个 DNS 服务器，任一可达即视为在线。
     *
     * @return true 表示网络可用，false 表示离线
     */
    public static boolean isNetworkAvailable() {
        // 先试主 DNS
        if (isReachable(DNS_PRIMARY, DNS_PORT, TIMEOUT_MS)) {
            return true;
        }
        // 再试备用 DNS
        return isReachable(DNS_BACKUP, DNS_PORT, TIMEOUT_MS);
    }

    /**
     * 检测到指定主机的 TCP 连通性。
     */
    private static boolean isReachable(String host, int port, int timeoutMs) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
