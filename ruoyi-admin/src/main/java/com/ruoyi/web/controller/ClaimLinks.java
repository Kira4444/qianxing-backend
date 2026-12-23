package com.ruoyi.web.controller;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.jdbc.core.JdbcTemplate;

/** The database stores only a digest. The final six characters remain a support reference. */
final class ClaimLinks {
    static final String ALPHABET="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecretKeySpec key;

    ClaimLinks(String secret) {
        if (secret == null || secret.isBlank()) throw new IllegalArgumentException("Missing link key");
        key = new SecretKeySpec(mac(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"),
            "qianxing/claim-links/v1"), "HmacSHA256");
    }

    private static byte[] mac(SecretKeySpec key, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    static String digest(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    private String sign(String context, String suffix) {
        byte[] bytes=mac(key,context+":"+suffix);
        StringBuilder b=new StringBuilder(20);
        for(int i=0;i<14;i++)b.append(ALPHABET.charAt(bytes[i]&31));
        return b.append(suffix).toString();
    }

    String issue(String batch, String suffix) { return sign("issue:"+batch,suffix); }

    String forRecord(String batch, String suffix, String digest) {
        String token=issue(batch,suffix);
        return digest("QX"+token).equals(digest) ? token : sign("legacy:"+digest,suffix);
    }

    String resolve(JdbcTemplate db, String raw) {
        String direct=digest(raw);
        if (Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from qx_voucher where digest=?)",Boolean.class,direct))) return direct;
        // A historical alternate link authenticates the original row. Never create a second entitlement.
        String suffix=raw.substring(raw.length()-6);
        for (String stored:db.queryForList("select digest from qx_voucher where suffix=?",String.class,suffix)) {
            String alternate="QX"+sign("legacy:"+stored,suffix);
            if(MessageDigest.isEqual(raw.getBytes(StandardCharsets.US_ASCII),alternate.getBytes(StandardCharsets.US_ASCII)))return stored;
        }
        return direct;
    }
}
