package il.ozer.assistant.ui;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.io.File;

import il.ozer.assistant.BuildConfig;
import il.ozer.assistant.R;
import il.ozer.assistant.sys.Logs;
import il.ozer.assistant.sys.Updater;
import il.ozer.assistant.voice.Recognizer;

/** בדיקת עדכון (ידנית או אוטומטית), הורדה והתקנה; ומסך "אודות". */
final class UpdateFlow {
    private UpdateFlow() {
    }

    private static boolean running;

    static void check(Activity a, boolean manual) {
        if (running) return;
        running = true;
        if (manual) Toast.makeText(a, R.string.upd_checking, Toast.LENGTH_SHORT).show();
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Updater.Release r = null;
            String err = null;
            try {
                r = Updater.check(!Recognizer.bundled(a));
            } catch (Throwable t) {
                err = t.getMessage() != null ? t.getMessage() : t.toString();
            }
            Updater.checked(a.getApplicationContext());
            Updater.Release fr = r;
            String ferr = err;
            main.post(() -> {
                running = false;
                if (a.isFinishing() || a.isDestroyed()) return;
                if (fr != null && (manual || !Updater.skipped(a, fr))) offer(a, fr);
                else if (manual && ferr != null) Toast.makeText(a, a.getString(R.string.upd_failed, ferr), Toast.LENGTH_LONG).show();
                else if (manual) Toast.makeText(a, R.string.upd_none, Toast.LENGTH_SHORT).show();
            });
        }, "update").start();
    }

    private static void offer(Activity a, Updater.Release r) {
        String notes = r.notes == null ? "" : r.notes.trim();
        if (notes.length() > 1200) notes = notes.substring(0, 1200) + "…";
        new MaterialAlertDialogBuilder(a)
                .setTitle(a.getString(R.string.upd_available, r.version))
                .setIcon(R.drawable.ic_update)
                .setMessage(notes.isEmpty() ? null : notes)
                .setPositiveButton(R.string.upd_install, (d, w) -> download(a, r))
                .setNegativeButton(R.string.upd_later, (d, w) -> Updater.later(a, r))
                .show();
    }

    private static void download(Activity a, Updater.Release r) {
        if (!a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, R.string.upd_allow_install, Toast.LENGTH_LONG).show();
            Actions.openSettings(a, "install");
            return;
        }
        LinearProgressIndicator bar = new LinearProgressIndicator(a);
        bar.setIndeterminate(true);
        int pad = Math.round(24 * a.getResources().getDisplayMetrics().density);
        bar.setPadding(pad, pad / 2, pad, pad / 2);
        AlertDialog dlg = new MaterialAlertDialogBuilder(a)
                .setTitle(R.string.upd_downloading)
                .setView(bar)
                .setCancelable(false)
                .show();
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            File apk = null;
            String err = null;
            try {
                apk = Updater.download(a.getApplicationContext(), r, p -> main.post(() -> {
                    bar.setIndeterminate(false);
                    bar.setProgressCompat(p, true);
                }));
            } catch (Throwable t) {
                err = t.getMessage() != null ? t.getMessage() : t.toString();
                Logs.w(a.getApplicationContext(), "עדכון: " + t);
            }
            File fapk = apk;
            String ferr = err;
            main.post(() -> {
                try {
                    dlg.dismiss();
                } catch (Throwable ignored) {
                }
                if (fapk != null) {
                    try {
                        a.startActivity(Updater.install(a.getApplicationContext(), fapk));
                    } catch (Throwable t) {
                        Toast.makeText(a, a.getString(R.string.upd_failed, t.getMessage()), Toast.LENGTH_LONG).show();
                    }
                } else {
                    Toast.makeText(a, a.getString(R.string.upd_failed, ferr), Toast.LENGTH_LONG).show();
                }
            });
        }, "download").start();
    }

    static void about(Activity a) {
        new MaterialAlertDialogBuilder(a)
                .setTitle(a.getString(R.string.app_name) + " · " + a.getString(R.string.set_version, BuildConfig.VERSION_NAME))
                .setIcon(R.drawable.ic_spark)
                .setMessage(R.string.about_text)
                .setPositiveButton(R.string.ok, null)
                .setNeutralButton(R.string.about_licenses, (d, w) -> new MaterialAlertDialogBuilder(a)
                        .setTitle(R.string.about_licenses)
                        .setMessage(R.string.licenses_text)
                        .setPositiveButton(R.string.ok, null)
                        .show())
                .show();
    }
}
