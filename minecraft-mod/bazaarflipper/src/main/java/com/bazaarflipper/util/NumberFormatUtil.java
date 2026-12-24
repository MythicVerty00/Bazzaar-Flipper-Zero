package com.bazaarflipper.util;

import java.text.DecimalFormat;
import java.util.Locale;

/**
 * Formatting helpers for coins, quantities, percentages, and SkyBlock product IDs.
 */
public final class NumberFormatUtil {
    private static final DecimalFormat ONE_DEC = new DecimalFormat("0.0");
    private static final DecimalFormat TWO_DEC = new DecimalFormat("0.00");

    private NumberFormatUtil() {}

    public static String formatCoins(double value) {
        double abs = Math.abs(value);
        String sign = value < 0 ? "-" : "";
        if (abs >= 1_000_000_000.0) {
            return sign + TWO_DEC.format(abs / 1_000_000_000.0) + "B";
        }
        if (abs >= 1_000_000.0) {
            return sign + TWO_DEC.format(abs / 1_000_000.0) + "M";
        }
        if (abs >= 1_000.0) {
            return sign + ONE_DEC.format(abs / 1_000.0) + "K";
        }
        return sign + ONE_DEC.format(abs);
    }

    public static String formatCompactLong(long value) {
        long abs = Math.abs(value);
        String sign = value < 0 ? "-" : "";
        if (abs >= 1_000_000_000L) {
            return sign + TWO_DEC.format(abs / 1_000_000_000.0) + "B";
        }
        if (abs >= 1_000_000L) {
            return sign + ONE_DEC.format(abs / 1_000_000.0) + "M";
        }
        if (abs >= 1_000L) {
            return sign + ONE_DEC.format(abs / 1_000.0) + "K";
        }
        return Long.toString(value);
    }

    public static String formatPercent(double value) {
        return ONE_DEC.format(value) + "%";
    }

    public static String prettifyProductId(String productId) {
        if (productId == null || productId.isBlank()) {
            return "Unknown";
        }
        String normalized = productId.replace(':', ' ').replace('_', ' ').toLowerCase(Locale.ROOT);
        String[] parts = normalized.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) {
                continue;
            }
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1));
            }
        }
        return sb.toString();
    }
}
