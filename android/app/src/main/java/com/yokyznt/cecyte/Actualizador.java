package com.yokyznt.cecyte;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public final class Actualizador {
    private static final String BASE = "https://raw.githubusercontent.com/yokyznt/apps/main/";
    private static boolean corriendo = false;

    private Actualizador() {}

    public static void revisar(Activity a, String id) {
        if (corriendo) return;
        corriendo = true;
        Context ctx = a.getApplicationContext();
        new Thread(() -> {
            try {
                JSONObject j = new JSONObject(texto(abrir(BASE + id + ".json?t=" + System.currentTimeMillis())));
                long code = j.getLong("code");
                PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
                long mio = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
                if (code <= mio) return;
                SharedPreferences sp = ctx.getSharedPreferences("actualizador", 0);
                long ultimo = sp.getLong("pedido-" + code, 0);
                if (System.currentTimeMillis() - ultimo < 6 * 3600 * 1000L) return;
                File f = new File(ctx.getCacheDir(), "actualizacion-" + code + ".apk");
                long tam = j.optLong("tam", 0);
                if (!f.exists() || (tam > 0 && f.length() != tam)) {
                    File t = new File(ctx.getCacheDir(), "descarga.tmp");
                    try (InputStream in = abrir(j.getString("url")); OutputStream o = new FileOutputStream(t)) { copiar(in, o); }
                    if (tam > 0 && t.length() != tam) return;
                    if (!t.renameTo(f)) return;
                }
                sp.edit().putLong("pedido-" + code, System.currentTimeMillis()).apply();
                String version = j.optString("version", "");
                a.runOnUiThread(() -> {
                    Toast.makeText(a, "Actualizando a la versión " + version, Toast.LENGTH_LONG).show();
                    if (Build.VERSION.SDK_INT >= 26 && !ctx.getPackageManager().canRequestPackageInstalls()) {
                        Toast.makeText(a, "Activa «Permitir de esta fuente» para actualizar solo", Toast.LENGTH_LONG).show();
                        sp.edit().remove("pedido-" + code).apply();
                        a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.getPackageName())));
                        return;
                    }
                    new Thread(() -> { try { instalar(ctx, f); } catch (Exception ignored) {} }).start();
                });
            } catch (Exception ignored) {
            } finally {
                corriendo = false;
            }
        }).start();
    }

    private static void instalar(Context ctx, File f) throws Exception {
        PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(ctx.getPackageName());
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int sid = pi.createSession(p);
        try (PackageInstaller.Session s = pi.openSession(sid)) {
            try (InputStream in = new FileInputStream(f); OutputStream o = s.openWrite("app.apk", 0, f.length())) {
                copiar(in, o);
                s.fsync(o);
            }
            Intent i = new Intent(ctx, Receptor.class).setAction("actualizador.estado");
            int fl = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT : PendingIntent.FLAG_UPDATE_CURRENT;
            s.commit(PendingIntent.getBroadcast(ctx, sid, i, fl).getIntentSender());
        }
    }

    public static final class Receptor extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            if (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -99) != PackageInstaller.STATUS_PENDING_USER_ACTION) return;
            Intent v = Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class) : i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (v == null) return;
            v.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(v);
        }
    }

    private static InputStream abrir(String u) throws Exception {
        for (int n = 0; n < 6; n++) {
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(30000);
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            int r = c.getResponseCode();
            if (r >= 300 && r < 400) { u = new URL(new URL(u), c.getHeaderField("Location")).toString(); continue; }
            if (r != 200) throw new Exception("http " + r);
            return c.getInputStream();
        }
        throw new Exception("redirecciones");
    }

    private static String texto(InputStream in) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        copiar(in, o);
        in.close();
        return o.toString("UTF-8");
    }

    private static void copiar(InputStream in, OutputStream o) throws Exception {
        byte[] b = new byte[65536];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
    }
}
