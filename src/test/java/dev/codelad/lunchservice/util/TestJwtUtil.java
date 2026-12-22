package dev.codelad.lunchservice.util;

import io.jsonwebtoken.Jwts;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

/**
 * Утилита для генерации JWT токенов для интеграционных тестов.
 * Использует ту же логику декодирования ключей, что и JwtAuthenticationFilter.
 */
public class TestJwtUtil {

    // Ключи длиной ровно 32 байта (256 бит) для HmacSHA256 — совпадают с application-test.properties
    private static final String SECRET_KEY_STR = "eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHg=";
    private static final String BAR_AUTH_SECRET_KEY_STR = "eXl5eXl5eXl5eXl5eXl5eXl5eXl5eXl5eXl5eXl5eXk=";

    private static final SecretKey SECRET_KEY = createSigningKey(SECRET_KEY_STR);
    private static final SecretKey BAR_AUTH_SECRET_KEY = createSigningKey(BAR_AUTH_SECRET_KEY_STR);

    /**
     * Сгенерировать JWT токен для Auth Service (роль из БД).
     */
    public static String generateAuthServiceToken(String userUuid, String email) {
        return Jwts.builder()
                .subject(userUuid)
                .claim("userUuid", userUuid)
                .claim("email", email)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(SECRET_KEY)
                .compact();
    }

    /**
     * Сгенерировать JWT токен для Bar Auth (роль из user_type).
     */
    public static String generateBarAuthToken(String userId, String userType, Long venueId) {
        return Jwts.builder()
                .subject(userId)
                .claim("user_id", Long.parseLong(userId))
                .claim("user_type", userType)
                .claim("bar_id", venueId)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(BAR_AUTH_SECRET_KEY)
                .compact();
    }

    /**
     * Сгенерировать JWT токен для Global Admin (Bar Auth).
     */
    public static String generateGlobalAdminToken() {
        String externalId = "00000000-0000-0000-0000-000000000001";
        return Jwts.builder()
                .subject(externalId)
                .claim("user_id", 1L)
                .claim("user_type", "admin")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(BAR_AUTH_SECRET_KEY)
                .compact();
    }

    /**
     * Сгенерировать JWT токен для Bar Owner.
     */
    public static String generateBarOwnerToken(Long venueId) {
        String externalId = "00000000-0000-0000-0000-000000002001";
        return Jwts.builder()
                .subject(externalId)
                .claim("user_id", 2001L)
                .claim("user_type", "bar")
                .claim("bar_id", venueId)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(BAR_AUTH_SECRET_KEY)
                .compact();
    }

    /**
     * Сгенерировать JWT токен для Brew Owner.
     */
    public static String generateBrewOwnerToken(Long venueId) {
        String externalId = "00000000-0000-0000-0000-000000002002";
        return Jwts.builder()
                .subject(externalId)
                .claim("user_id", 2002L)
                .claim("user_type", "brew")
                .claim("bar_id", venueId)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(BAR_AUTH_SECRET_KEY)
                .compact();
    }

    /**
     * Сгенерировать JWT токен для обычного пользователя.
     */
    public static String generateUserToken(String userUuid) {
        return generateAuthServiceToken(userUuid, "user@example.com");
    }

    /**
     * Создать SecretKey точно так же, как JwtAuthenticationFilter.getSigningKey().
     * Сначала пробует Base64 decode, если не base64 — SHA-256 хеширование.
     */
    private static SecretKey createSigningKey(String secret) {
        try {
            // Пробуем декодировать как стандартный base64
            byte[] keyBytes = Base64.getDecoder().decode(secret);
            return new SecretKeySpec(keyBytes, "HmacSHA256");
        } catch (IllegalArgumentException e) {
            // Если не base64, хэшируем через SHA-256 для получения 32 байт
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                byte[] keyBytes = digest.digest(secret.getBytes(StandardCharsets.UTF_8));
                return new SecretKeySpec(keyBytes, "HmacSHA256");
            } catch (Exception hashEx) {
                throw new RuntimeException("Failed to create signing key from secret", hashEx);
            }
        }
    }
}
