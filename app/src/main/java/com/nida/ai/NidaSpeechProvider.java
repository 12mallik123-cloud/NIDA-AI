package com.nida.ai;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.speech.RecognitionService;

import java.util.List;

/** Resolves the system speech-recognition provider so permission errors are actionable. */
public final class NidaSpeechProvider {
    private NidaSpeechProvider() { }

    public static ComponentName resolve(Context context) {
        try {
            String selected = Settings.Secure.getString(
                    context.getContentResolver(), "voice_recognition_service");
            if (selected != null && !selected.trim().isEmpty()) {
                ComponentName component = ComponentName.unflattenFromString(selected);
                if (component != null) return component;
            }
        } catch (Exception ignored) { }

        try {
            Intent query = new Intent(RecognitionService.SERVICE_INTERFACE);
            List<ResolveInfo> services = context.getPackageManager()
                    .queryIntentServices(query, PackageManager.MATCH_DEFAULT_ONLY);
            if (services != null) {
                for (ResolveInfo info : services) {
                    if (info.serviceInfo != null && info.serviceInfo.enabled) {
                        return new ComponentName(
                                info.serviceInfo.packageName, info.serviceInfo.name);
                    }
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    public static String packageName(Context context) {
        ComponentName component = resolve(context);
        return component == null ? null : component.getPackageName();
    }

    public static String displayName(Context context) {
        String pkg = packageName(context);
        if (pkg == null) return "No speech provider found";
        try {
            return String.valueOf(context.getPackageManager().getApplicationLabel(
                    context.getPackageManager().getApplicationInfo(pkg, 0)));
        } catch (Exception error) {
            return pkg;
        }
    }

    public static boolean hasMicrophonePermission(Context context) {
        String pkg = packageName(context);
        if (pkg == null) return false;
        return context.getPackageManager().checkPermission(
                Manifest.permission.RECORD_AUDIO, pkg) == PackageManager.PERMISSION_GRANTED;
    }

    public static String diagnostic(Context context) {
        ComponentName component = resolve(context);
        if (component == null) {
            return "Speech provider: not found. Check Android Speech Services installation.";
        }

        String pkg = component.getPackageName();
        String name = displayName(context);
        boolean micGranted = hasMicrophonePermission(context);

        return "Speech provider: " + name + " (" + pkg + ")\n"
                + "Provider microphone permission: "
                + (micGranted ? "granted" : "not granted / provider-managed");
    }

    public static boolean openSettings(Context context) {
        String pkg = packageName(context);
        if (pkg == null) return false;
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(android.net.Uri.parse("package:" + pkg));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Exception error) {
            return false;
        }
    }
}
