package com.lexi.notification.service;

import com.lexi.common.error.BadRequestException;

import java.net.URI;
import java.util.Locale;

/**
 * Validates Web Push subscription endpoints to enforce HTTPS and block
 * localhost / loopback / private-network SSRF targets (Section 14.7).
 */
public final class PushEndpointValidator {

  private PushEndpointValidator() {
  }

  public static String validate(String rawEndpoint) {
    if (rawEndpoint == null || rawEndpoint.isBlank()) {
      throw new BadRequestException("Push endpoint must not be blank");
    }

    String trimmed = rawEndpoint.trim();
    URI uri;
    try {
      uri = URI.create(trimmed);
    } catch (IllegalArgumentException ex) {
      throw new BadRequestException("Invalid push endpoint URL");
    }

    if (!"https".equalsIgnoreCase(uri.getScheme())) {
      throw new BadRequestException("Push endpoint must use HTTPS");
    }

    String host = uri.getHost();
    if (host == null || host.isBlank()) {
      throw new BadRequestException("Push endpoint must include a valid host");
    }

    String lowerHost = host.toLowerCase(Locale.ROOT);
    if (isForbiddenHost(lowerHost)) {
      throw new BadRequestException("Push endpoint host is not allowed");
    }

    if (uri.getUserInfo() != null) {
      throw new BadRequestException("Push endpoint must not contain user info");
    }

    return trimmed;
  }

  private static boolean isForbiddenHost(String host) {
    if ("localhost".equals(host)
        || host.endsWith(".localhost")
        || host.endsWith(".local")
        || host.endsWith(".internal")
        || "::1".equals(host)
        || "[::1]".equals(host)
        || "0.0.0.0".equals(host)) {
      return true;
    }

    // Block common IPv4 loopback / private / link-local ranges
    if (host.startsWith("127.")
        || host.startsWith("10.")
        || host.startsWith("192.168.")
        || host.startsWith("169.254.")) {
      return true;
    }

    if (host.startsWith("172.")) {
      String[] parts = host.split("\\.");
      if (parts.length == 4) {
        try {
          int second = Integer.parseInt(parts[1]);
          if (second >= 16 && second <= 31) {
            return true;
          }
        } catch (NumberFormatException ignored) {
          // Not numeric IPv4
        }
      }
    }

    return false;
  }
}
