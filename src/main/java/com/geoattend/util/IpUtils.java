package com.geoattend.util;

import jakarta.servlet.http.HttpServletRequest;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

public final class IpUtils {

    private IpUtils() {
    }

    public static String clientIp(HttpServletRequest request, boolean trustProxy) {
        if (trustProxy) {
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                return xff.split(",")[0].trim();
            }
        }
        return request.getRemoteAddr();
    }

    /**
     * True if ip matches any rule in the comma separated list. A rule may be an exact IP,
     * a CIDR block ("41.59.12.0/24") or a prefix ending in "." or ":" ("41.59.12.").
     * An empty list allows everything.
     */
    public static boolean isAllowed(String ip, String rules) {
        if (rules == null || rules.isBlank()) {
            return true;
        }
        if (ip == null) {
            return false;
        }
        return Arrays.stream(rules.split(","))
                .map(String::trim)
                .filter(r -> !r.isEmpty())
                .anyMatch(rule -> matches(ip, rule));
    }

    private static boolean matches(String ip, String rule) {
        if (rule.contains("/")) {
            return inCidr(ip, rule);
        }
        if (rule.endsWith(".") || rule.endsWith(":")) {
            return ip.startsWith(rule);
        }
        return ip.equals(rule);
    }

    private static boolean inCidr(String ip, String cidr) {
        try {
            String[] parts = cidr.split("/");
            byte[] net = InetAddress.getByName(parts[0]).getAddress();
            byte[] addr = InetAddress.getByName(ip).getAddress();
            if (net.length != addr.length) {
                return false;
            }
            int bits = Integer.parseInt(parts[1]);
            for (int i = 0; i < net.length && bits > 0; i++, bits -= 8) {
                int mask = bits >= 8 ? 0xFF : (0xFF << (8 - bits)) & 0xFF;
                if ((net[i] & mask) != (addr[i] & mask)) {
                    return false;
                }
            }
            return true;
        } catch (UnknownHostException | RuntimeException e) {
            return false;
        }
    }
}
