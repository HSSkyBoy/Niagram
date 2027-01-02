package org.telegram.utils.proxy;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Pure-Java configuration parser, validator, and link builder for basic VLESS proxies
 * (TCP / WebSocket / HTTPUpgrade with None or TLS security).
 * Rejects unsupported advanced modes such as REALITY, XTLS Vision flows, gRPC, and XHTTP.
 */
public final class VlessConfig {

    public enum Transport {
        TCP("tcp"),
        WS("ws"),
        HTTPUPGRADE("httpupgrade");

        public final String wireName;

        Transport(String wireName) {
            this.wireName = wireName;
        }
    }

    public enum Security {
        NONE("none"),
        TLS("tls");

        public final String wireName;

        Security(String wireName) {
            this.wireName = wireName;
        }
    }

    public final String host;
    public final int port;
    public final String uuid;
    public final byte[] uuidBytes;
    public final Transport transport;
    public final Security security;
    public final String sni;
    public final String httpHost;
    public final String path;
    public final List<String> alpn;
    public final boolean allowInsecure;
    public final String remark;

    private VlessConfig(
            String host,
            int port,
            String uuid,
            byte[] uuidBytes,
            Transport transport,
            Security security,
            String sni,
            String httpHost,
            String path,
            List<String> alpn,
            boolean allowInsecure,
            String remark
    ) {
        this.host = host;
        this.port = port;
        this.uuid = uuid;
        this.uuidBytes = Arrays.copyOf(uuidBytes, uuidBytes.length);
        this.transport = transport;
        this.security = security;
        this.sni = sni;
        this.httpHost = httpHost;
        this.path = path;
        this.alpn = Collections.unmodifiableList(new ArrayList<>(alpn));
        this.allowInsecure = allowInsecure;
        this.remark = remark;
    }

    public static String normalizeUuid(String raw) {
        byte[] bytes = parseUuidBytes(raw);
        if (bytes == null) {
            return null;
        }
        char[] hex = toHex(bytes).toCharArray();
        StringBuilder sb = new StringBuilder(36);
        sb.append(hex, 0, 8).append('-')
                .append(hex, 8, 4).append('-')
                .append(hex, 12, 4).append('-')
                .append(hex, 16, 4).append('-')
                .append(hex, 20, 12);
        return sb.toString();
    }

    public static byte[] parseUuidBytes(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        String compact;
        if (trimmed.length() == 36) {
            if (trimmed.charAt(8) != '-' || trimmed.charAt(13) != '-'
                    || trimmed.charAt(18) != '-' || trimmed.charAt(23) != '-') {
                return null;
            }
            compact = trimmed.substring(0, 8)
                    + trimmed.substring(9, 13)
                    + trimmed.substring(14, 18)
                    + trimmed.substring(19, 23)
                    + trimmed.substring(24, 36);
        } else if (trimmed.length() == 32) {
            compact = trimmed;
        } else {
            return null;
        }
        byte[] out = new byte[16];
        for (int i = 0; i < 16; i++) {
            int hi = Character.digit(compact.charAt(i * 2), 16);
            int lo = Character.digit(compact.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) {
                return null;
            }
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    public static VlessConfig parseUri(String uriString) {
        if (uriString == null) {
            return null;
        }
        String s = uriString.trim();
        if (s.length() < 10 || !s.regionMatches(true, 0, "vless://", 0, 8)) {
            return null;
        }
        String rest = s.substring(8);

        String remark = "";
        int hashIdx = rest.indexOf('#');
        if (hashIdx >= 0) {
            remark = percentDecode(rest.substring(hashIdx + 1));
            rest = rest.substring(0, hashIdx);
        }

        String query = "";
        int queryIdx = rest.indexOf('?');
        if (queryIdx >= 0) {
            query = rest.substring(queryIdx + 1);
            rest = rest.substring(0, queryIdx);
        }

        // Ignore trailing slash after authority if present.
        int slashIdx = rest.indexOf('/');
        if (slashIdx >= 0) {
            String trailing = rest.substring(slashIdx + 1);
            if (!trailing.isEmpty()) {
                return null;
            }
            rest = rest.substring(0, slashIdx);
        }

        ParsedAuthority authority = parseAuthority(rest, false);
        if (authority == null) {
            return null;
        }
        String rawUuid = percentDecode(authority.user);
        return fromParams(authority.host, authority.port, rawUuid, query, remark);
    }

    /**
     * Returns true iff {@code uriString} has a syntactically valid {@code vless://user@host:port}
     * authority (including bracketed IPv6) with no whitespace in the authority part, without
     * rejecting unsupported modes such as REALITY, XTLS Vision flows, gRPC, or XHTTP.
     */
    public static boolean looksLikeVlessLink(String uriString) {
        if (uriString == null) {
            return false;
        }
        String s = uriString.trim();
        if (s.length() < 10 || !s.regionMatches(true, 0, "vless://", 0, 8)) {
            return false;
        }
        String rest = s.substring(8);

        int hashIdx = rest.indexOf('#');
        if (hashIdx >= 0) {
            rest = rest.substring(0, hashIdx);
        }

        int queryIdx = rest.indexOf('?');
        if (queryIdx >= 0) {
            rest = rest.substring(0, queryIdx);
        }

        int slashIdx = rest.indexOf('/');
        if (slashIdx >= 0) {
            if (!rest.substring(slashIdx + 1).isEmpty()) {
                return false;
            }
            rest = rest.substring(0, slashIdx);
        }

        return parseAuthority(rest, true) != null;
    }

    /**
     * Returns a short non-null diagnostic for unsupported VLESS query options
     * (e.g. {@code "security=reality"}, {@code "flow=xtls-rprx-vision"}, {@code "type=grpc"}),
     * or {@code ""} if the link is supported or the reason is unknown.
     */
    public static String describeUnsupportedReason(String uriString) {
        if (uriString == null) {
            return "";
        }
        String s = uriString.trim();
        if (s.length() < 10 || !s.regionMatches(true, 0, "vless://", 0, 8)) {
            return "";
        }
        if (parseUri(s) != null) {
            return "";
        }
        String rest = s.substring(8);
        int hashIdx = rest.indexOf('#');
        if (hashIdx >= 0) {
            rest = rest.substring(0, hashIdx);
        }
        int queryIdx = rest.indexOf('?');
        if (queryIdx < 0) {
            return "";
        }
        Map<String, String> params = parseQuery(rest.substring(queryIdx + 1));

        String security = trimLower(params.get("security"));
        if (!security.isEmpty() && !"none".equals(security) && !"tls".equals(security)) {
            return "security=" + security;
        }
        String flow = trim(params.get("flow"));
        if (!flow.isEmpty()) {
            return "flow=" + flow;
        }
        String type = trimLower(params.get("type"));
        if (!type.isEmpty() && !"tcp".equals(type) && !"raw".equals(type)
                && !"ws".equals(type) && !"httpupgrade".equals(type)) {
            return "type=" + type;
        }
        String encryption = trimLower(params.get("encryption"));
        if (!encryption.isEmpty() && !"none".equals(encryption)) {
            return "encryption=" + encryption;
        }
        return "";
    }

    private static final class ParsedAuthority {
        final String user;
        final String host;
        final int port;

        ParsedAuthority(String user, String host, int port) {
            this.user = user;
            this.host = host;
            this.port = port;
        }
    }

    private static ParsedAuthority parseAuthority(String authority, boolean rejectWhitespace) {
        if (rejectWhitespace && containsWhitespace(authority)) {
            return null;
        }
        int atIdx = authority.lastIndexOf('@');
        if (atIdx <= 0 || atIdx >= authority.length() - 1) {
            return null;
        }
        String user = authority.substring(0, atIdx);
        String hostPort = authority.substring(atIdx + 1).trim();

        String host;
        String portStr;
        if (hostPort.startsWith("[")) {
            int closeBracket = hostPort.indexOf(']');
            if (closeBracket <= 1 || closeBracket + 2 >= hostPort.length() || hostPort.charAt(closeBracket + 1) != ':') {
                return null;
            }
            host = hostPort.substring(1, closeBracket);
            portStr = hostPort.substring(closeBracket + 2);
        } else {
            int colonIdx = hostPort.lastIndexOf(':');
            if (colonIdx <= 0 || colonIdx >= hostPort.length() - 1) {
                return null;
            }
            if (hostPort.indexOf(':') != colonIdx) {
                // Unbracketed IPv6 literal with port is ambiguous.
                return null;
            }
            host = hostPort.substring(0, colonIdx);
            portStr = hostPort.substring(colonIdx + 1);
        }

        if (host.trim().isEmpty()) {
            return null;
        }
        String trimmedPort = portStr.trim();
        if (trimmedPort.isEmpty()) {
            return null;
        }
        for (int i = 0; i < trimmedPort.length(); i++) {
            char c = trimmedPort.charAt(i);
            if (c < '0' || c > '9') {
                return null;
            }
        }
        int port;
        try {
            port = Integer.parseInt(trimmedPort);
        } catch (NumberFormatException e) {
            return null;
        }
        if (port <= 0 || port > 65535) {
            return null;
        }
        return new ParsedAuthority(user, host, port);
    }

    public static VlessConfig fromParams(String address, int port, String rawUuid, String paramsQuery, String remark) {
        if (address == null || port <= 0 || port > 65535) {
            return null;
        }
        String host = normalizeHost(address);
        if (host.isEmpty() || containsWhitespace(host)) {
            return null;
        }
        byte[] uuidBytes = parseUuidBytes(rawUuid);
        if (uuidBytes == null) {
            return null;
        }
        String uuid = normalizeUuid(rawUuid);
        if (uuid == null) {
            return null;
        }

        Map<String, String> params = parseQuery(paramsQuery);

        String encryption = trimLower(params.get("encryption"));
        if (!encryption.isEmpty() && !"none".equals(encryption)) {
            return null;
        }

        String flow = trim(params.get("flow"));
        if (!flow.isEmpty()) {
            // Reject xtls-rprx-vision and other unsupported flow controls cleanly.
            return null;
        }

        String typeParam = trimLower(params.get("type"));
        Transport transport;
        if (typeParam.isEmpty() || "tcp".equals(typeParam) || "raw".equals(typeParam)) {
            transport = Transport.TCP;
        } else if ("ws".equals(typeParam)) {
            transport = Transport.WS;
        } else if ("httpupgrade".equals(typeParam)) {
            transport = Transport.HTTPUPGRADE;
        } else {
            return null;
        }

        String securityParam = trimLower(params.get("security"));
        Security security;
        if (securityParam.isEmpty() || "none".equals(securityParam)) {
            security = Security.NONE;
        } else if ("tls".equals(securityParam)) {
            security = Security.TLS;
        } else {
            // Reject reality and unknown security layers cleanly.
            return null;
        }

        String rawSni = params.get("sni");
        String rawHttpHost = params.get("host");
        String rawPath = params.get("path");
        if (containsCrlf(rawSni) || containsCrlf(rawHttpHost) || containsCrlf(rawPath)) {
            return null;
        }
        String sni = trim(rawSni);
        String httpHost = trim(rawHttpHost);
        String path = trim(rawPath);
        if (containsWhitespace(sni) || containsWhitespace(httpHost) || containsWhitespace(path)) {
            return null;
        }
        if (transport == Transport.WS || transport == Transport.HTTPUPGRADE) {
            if (path.isEmpty()) {
                path = "/";
            } else if (!path.startsWith("/")) {
                path = "/" + path;
            }
        } else {
            path = "";
        }

        List<String> alpn = new ArrayList<>();
        String alpnRaw = trim(params.get("alpn"));
        if (!alpnRaw.isEmpty()) {
            for (String item : alpnRaw.split(",")) {
                String trimmedItem = item.trim();
                if (!trimmedItem.isEmpty()) {
                    alpn.add(trimmedItem);
                }
            }
        }

        String allowInsecureRaw = trimLower(params.get("allowinsecure"));
        if (allowInsecureRaw.isEmpty()) {
            allowInsecureRaw = trimLower(params.get("insecure"));
        }
        boolean allowInsecure = "1".equals(allowInsecureRaw) || "true".equals(allowInsecureRaw);

        return new VlessConfig(
                host,
                port,
                uuid,
                uuidBytes,
                transport,
                security,
                sni,
                httpHost,
                path,
                alpn,
                allowInsecure,
                remark != null ? remark.trim() : ""
        );
    }

    public static boolean isValidBasic(String address, int port, String uuid, String paramsQuery) {
        return fromParams(address, port, uuid, paramsQuery, "") != null;
    }

    public static String normalizeHost(String raw) {
        if (raw == null) {
            return "";
        }
        String host = raw.trim();
        if (host.length() >= 2 && host.charAt(0) == '[' && host.charAt(host.length() - 1) == ']') {
            host = host.substring(1, host.length() - 1).trim();
        }
        return host;
    }

    public String getEffectiveSni() {
        if (!sni.isEmpty()) {
            return sni;
        }
        if (!httpHost.isEmpty()) {
            return stripPort(httpHost);
        }
        return host;
    }

    public String getEffectiveHttpHost() {
        if (!httpHost.isEmpty()) {
            return httpHost;
        }
        if (!sni.isEmpty()) {
            return sni;
        }
        return formatHostForAuthority(host);
    }

    public String toCanonicalQuery() {
        StringBuilder sb = new StringBuilder();
        appendQueryParam(sb, "encryption", "none");
        appendQueryParam(sb, "type", transport.wireName);
        appendQueryParam(sb, "security", security.wireName);
        if (!sni.isEmpty()) {
            appendQueryParam(sb, "sni", sni);
        }
        if (!httpHost.isEmpty()) {
            appendQueryParam(sb, "host", httpHost);
        }
        if (!path.isEmpty() && (transport == Transport.WS || transport == Transport.HTTPUPGRADE)) {
            appendQueryParam(sb, "path", path);
        }
        if (!alpn.isEmpty()) {
            StringBuilder alpnJoined = new StringBuilder();
            for (int i = 0; i < alpn.size(); i++) {
                if (i > 0) {
                    alpnJoined.append(',');
                }
                alpnJoined.append(alpn.get(i));
            }
            appendQueryParam(sb, "alpn", alpnJoined.toString());
        }
        if (allowInsecure) {
            appendQueryParam(sb, "allowInsecure", "1");
        }
        return sb.toString();
    }

    public static String buildLink(String address, int port, String uuid, String paramsQuery, String remark) {
        VlessConfig config = fromParams(address, port, uuid, paramsQuery, remark);
        if (config == null) {
            String hostPart = formatHostForAuthority(normalizeHost(address));
            StringBuilder fallback = new StringBuilder("vless://")
                    .append(uuid != null ? uuid.trim() : "")
                    .append('@')
                    .append(hostPart)
                    .append(':')
                    .append(port);
            String q = paramsQuery != null ? paramsQuery.trim() : "";
            if (q.startsWith("?")) {
                q = q.substring(1);
            }
            if (!q.isEmpty()) {
                fallback.append('?').append(q);
            }
            if (remark != null && !remark.trim().isEmpty()) {
                fallback.append('#').append(urlEncode(remark.trim()));
            }
            return fallback.toString();
        }
        StringBuilder sb = new StringBuilder("vless://")
                .append(config.uuid)
                .append('@')
                .append(formatHostForAuthority(config.host))
                .append(':')
                .append(config.port)
                .append('?')
                .append(config.toCanonicalQuery());
        if (!config.remark.isEmpty()) {
            sb.append('#').append(urlEncode(config.remark));
        }
        return sb.toString();
    }

    public static String formatHostForAuthority(String host) {
        if (host == null) {
            return "";
        }
        if (host.indexOf(':') >= 0 && !(host.startsWith("[") && host.endsWith("]"))) {
            return "[" + host + "]";
        }
        return host;
    }

    private static String stripPort(String authority) {
        if (authority.startsWith("[")) {
            int close = authority.indexOf(']');
            return close > 1 ? authority.substring(1, close) : authority;
        }
        int colon = authority.lastIndexOf(':');
        if (colon > 0 && authority.indexOf(':') == colon) {
            return authority.substring(0, colon);
        }
        return authority;
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> map = new LinkedHashMap<>();
        if (query == null) {
            return map;
        }
        String q = query.trim();
        if (q.startsWith("?")) {
            q = q.substring(1);
        }
        if (q.isEmpty()) {
            return map;
        }
        for (String pair : q.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key;
            String value;
            if (eq >= 0) {
                key = urlDecode(pair.substring(0, eq)).trim().toLowerCase(Locale.ROOT);
                value = urlDecode(pair.substring(eq + 1));
            } else {
                key = urlDecode(pair).trim().toLowerCase(Locale.ROOT);
                value = "";
            }
            if (!key.isEmpty()) {
                map.put(key, value);
            }
        }
        return map;
    }

    private static void appendQueryParam(StringBuilder sb, String key, String value) {
        if (sb.length() > 0) {
            sb.append('&');
        }
        sb.append(urlEncode(key)).append('=').append(urlEncode(value));
    }

    private static String percentDecode(String value) {
        if (value == null || value.isEmpty()) {
            return value == null ? "" : value;
        }
        try {
            return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return value;
        }
    }

    private static String urlDecode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return value;
        }
    }

    private static String urlEncode(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20");
        } catch (Exception e) {
            return value;
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static String trimLower(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean containsCrlf(String value) {
        if (value == null) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\r' || c == '\n') {
                return true;
            }
        }
        return false;
    }

    private static boolean containsWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static String toHex(byte[] bytes) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = digits[v >>> 4];
            out[i * 2 + 1] = digits[v & 0x0F];
        }
        return new String(out);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof VlessConfig)) {
            return false;
        }
        VlessConfig that = (VlessConfig) o;
        return port == that.port
                && allowInsecure == that.allowInsecure
                && Objects.equals(host, that.host)
                && Objects.equals(uuid, that.uuid)
                && transport == that.transport
                && security == that.security
                && Objects.equals(sni, that.sni)
                && Objects.equals(httpHost, that.httpHost)
                && Objects.equals(path, that.path)
                && Objects.equals(alpn, that.alpn)
                && Objects.equals(remark, that.remark);
    }

    @Override
    public int hashCode() {
        return Objects.hash(host, port, uuid, transport, security, sni, httpHost, path, alpn, allowInsecure, remark);
    }
}
