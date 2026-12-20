package me.lauriichan.maven.syxmodsetup;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.invoke.VarHandle;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Map;

import net.fabricmc.accesswidener.AccessWidener;

public final class AccessWidenerUtil {

    private static VarHandle classAccess, methodAccess, fieldAccess;

    static {
        try {
            Lookup lookup = MethodHandles.lookup();
            Lookup accessWidenerLookup = MethodHandles.privateLookupIn(AccessWidener.class, lookup);
            classAccess = accessWidenerLookup.findVarHandle(AccessWidener.class, "classAccess", Map.class);
            methodAccess = accessWidenerLookup.findVarHandle(AccessWidener.class, "methodAccess", Map.class);
            fieldAccess = accessWidenerLookup.findVarHandle(AccessWidener.class, "fieldAccess", Map.class);
        } catch (IllegalAccessException | NoSuchFieldException exp) {
            throw new IllegalStateException("Reflections don't work here :/", exp);
        }
    }

    private AccessWidenerUtil() {
        throw new UnsupportedOperationException();
    }

    @SuppressWarnings("unchecked")
    public static String hash(AccessWidener widener) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            StringBuilder builder = new StringBuilder();
            ((Map<String, ?>) classAccess.get(widener)).entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> updateString(builder, digest, "class", entry));
            ((Map<?, ?>) methodAccess.get(widener)).entrySet().stream().sorted(Comparator.comparing(entry -> entry.getKey().toString()))
                .forEach(entry -> updateEntryTriple(builder, digest, "method", entry));
            ((Map<?, ?>) fieldAccess.get(widener)).entrySet().stream().sorted(Comparator.comparing(entry -> entry.getKey().toString()))
                .forEach(entry -> updateEntryTriple(builder, digest, "field", entry));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void updateString(StringBuilder builder, MessageDigest digest, String type, Map.Entry<String, ?> entry) {
        builder.append(type).append('@').append(entry.getKey()).append(':').append(entry.getValue()).append(';');
        digest.update(builder.toString().getBytes(StandardCharsets.UTF_8));
        builder.setLength(0);
    }

    private static void updateEntryTriple(StringBuilder builder, MessageDigest digest, String type, Map.Entry<?, ?> entry) {
        builder.append(type).append('@').append(entry.getKey()).append(':').append(entry.getValue()).append(';');
        digest.update(builder.toString().getBytes(StandardCharsets.UTF_8));
        builder.setLength(0);
    }

}
