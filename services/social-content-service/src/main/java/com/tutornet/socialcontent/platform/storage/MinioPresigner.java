package com.tutornet.socialcontent.platform.storage;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class MinioPresigner {
    private static final DateTimeFormatter AMZ_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DAY =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);
    private final MinioStorageProperties properties;
    private final Clock clock;

    public MinioPresigner(MinioStorageProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public String presignPut(String objectKey, String contentType) {
        if (properties.endpoint() == null
                || properties.bucket() == null
                || properties.bucket().isBlank()
                || properties.accessKey() == null
                || properties.accessKey().isBlank()
                || properties.secretKey() == null
                || properties.secretKey().isBlank())
            throw new IllegalStateException("MinIO storage is not configured.");
        Duration ttl = properties.presignTtl() == null ? Duration.ofMinutes(10) : properties.presignTtl();
        if (ttl.isNegative() || ttl.isZero() || ttl.compareTo(Duration.ofDays(7)) > 0)
            throw new IllegalStateException("MinIO presign TTL must be between 1 second and 7 days.");
        var now = clock.instant();
        String date = DAY.format(now);
        String timestamp = AMZ_DATE.format(now);
        String region = properties.region() == null ? "us-east-1" : properties.region();
        URI endpoint = properties.endpoint();
        String path = "/" + encodePath(properties.bucket()) + "/" + encodePath(objectKey);
        String host = endpoint.getHost() + (endpoint.getPort() < 0 ? "" : ":" + endpoint.getPort());
        String scope = date + "/" + region + "/s3/aws4_request";
        String credential = properties.accessKey() + "/" + scope;
        String canonicalQuery = "X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Credential=" + encode(credential)
                + "&X-Amz-Date=" + encode(timestamp) + "&X-Amz-Expires=" + ttl.toSeconds()
                + "&X-Amz-SignedHeaders=content-type%3Bhost";
        String canonicalHeaders = "content-type:"
                + (contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType.trim())
                + "\nhost:" + host + "\n";
        String canonicalRequest = "PUT\n" + path + "\n" + canonicalQuery + "\n" + canonicalHeaders
                + "\ncontent-type;host\nUNSIGNED-PAYLOAD";
        String toSign = "AWS4-HMAC-SHA256\n" + timestamp + "\n" + scope + "\n" + sha256(canonicalRequest);
        byte[] kDate = hmac(("AWS4" + properties.secretKey()).getBytes(StandardCharsets.UTF_8), date);
        byte[] kRegion = hmac(kDate, region);
        byte[] kService = hmac(kRegion, "s3");
        byte[] kSigning = hmac(kService, "aws4_request");
        String signature = HexFormat.of().formatHex(hmac(kSigning, toSign));
        String prefix = endpoint.toString().replaceAll("/$", "");
        return prefix + path + "?" + canonicalQuery + "&X-Amz-Signature=" + signature;
    }

    private static String encodePath(String s) {
        return java.util.Arrays.stream(s.split("/", -1))
                .map(MinioPresigner::encode)
                .reduce((a, b) -> a + "/" + b)
                .orElse("");
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20").replace("%7E", "~");
    }

    private static byte[] hmac(byte[] key, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("Could not sign MinIO request.", ex);
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
