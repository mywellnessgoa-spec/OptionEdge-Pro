package com.optionedge.pro;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

final class LocalSession {
  private static final String ALIAS = "optionedge.dhan";

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("local_session", 0);
  }

  static ReviewPolicy policy(Context c) {
    SharedPreferences p = c.getSharedPreferences("reviews", 0);
    return new ReviewPolicy(
        p.getInt("minutes", 60),
        p.getInt("min", 15),
        p.getInt("max", 120),
        p.getBoolean("adaptive", true),
        p.getBoolean("expiry", true),
        p.getBoolean("adjust", true),
        new double[] {.75, 1, 1.5}[p.getInt("sensitivity", 1)]);
  }

  static boolean enabled(Context c) {
    return prefs(c).getBoolean("monitor", false);
  }

  static void disable(Context c) {
    prefs(c).edit().putBoolean("monitor", false).apply();
  }

  static SecretKey backupKey(boolean create) throws Exception {
    return load("optionedge.backups", create);
  }

  private static SecretKey key(boolean create) throws Exception {
    return load(ALIAS, create);
  }

  private static synchronized SecretKey load(String alias, boolean create) throws Exception {
    KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
    ks.load(null);
    if (!create || ks.containsAlias(alias)) return (SecretKey) ks.getKey(alias, null);
    KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
    g.init(
        new KeyGenParameterSpec.Builder(
                alias, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build());
    return g.generateKey();
  }

  static void save(Context c, String id, String token) throws Exception {
    Book.check(!id.isEmpty() && !token.isEmpty(), "Enter Dhan client ID and token");
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE, key(true));
    byte[] data = cipher.doFinal(new JSONArray().put(id).put(token).toString().getBytes("UTF-8"));
    Book.check(
        prefs(c)
            .edit()
            .putString("iv", Base64.encodeToString(cipher.getIV(), 2))
            .putString("data", Base64.encodeToString(data, 2))
            .putBoolean("monitor", true)
            .commit(),
        "Cannot save session");
  }

  static JSONArray read(Context c) throws Exception {
    SharedPreferences p = prefs(c);
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(
        Cipher.DECRYPT_MODE,
        key(false),
        new GCMParameterSpec(128, Base64.decode(p.getString("iv", ""), 2)));
    return new JSONArray(
        new String(cipher.doFinal(Base64.decode(p.getString("data", ""), 2)), "UTF-8"));
  }
}
