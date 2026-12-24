package com.nida.ai;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** NIDA AI v0.1: Arabic voice commands and a lightweight optional home screen. */
public class MainActivity extends Activity {
    private static final int REQUEST_AUDIO = 7101;
    private static final int REQUEST_HOME = 7102;

    private final List<AppEntry> apps = new ArrayList<>();
    private LinearLayout appList;
    private TextView status;
    private EditText commandField;
    private SpeechRecognizer recognizer;
    private AudioManager audio;
    private String category = "الكل";
    private String sortMode = "name";

    private static class AppEntry {
        final String name;
        final String packageName;
        final android.graphics.drawable.Drawable icon;
        final String group;

        AppEntry(String name, String packageName,
                 android.graphics.drawable.Drawable icon, String group) {
            this.name = name;
            this.packageName = packageName;
            this.icon = icon;
            this.group = group;
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        buildUi();
        loadApps();
        renderApps();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private LinearLayout.LayoutParams full() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }

    private Button button(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFF080D19);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(24), dp(18), dp(28));
        scroll.addView(root);

        TextView brand = text("NIDA AI", 30, 0xFFF4F6FF, true);
        brand.setGravity(Gravity.CENTER);
        root.addView(brand, full());

        TextView tagline = text("تحكّم بهاتفك بصوتك", 15, 0xFF9EACCA, false);
        tagline.setGravity(Gravity.CENTER);
        tagline.setPadding(0, dp(4), 0, dp(18));
        root.addView(tagline, full());

        Button mic = button("🎙  تحدث إلى NIDA", this::listen);
        mic.setTextSize(17);
        mic.setTextColor(0xFFFFFFFF);
        mic.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF3157C8));
        root.addView(mic, full());

        commandField = new EditText(this);
        commandField.setSingleLine(true);
        commandField.setTextColor(0xFFF4F6FF);
        commandField.setHintTextColor(0xFF8995B1);
        commandField.setHint("اكتب أمراً، مثل: افتح واتساب");
        commandField.setTextSize(15);
        commandField.setPadding(dp(14), dp(11), dp(14), dp(11));
        commandField.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF7186BD));
        LinearLayout.LayoutParams fieldParams = full();
        fieldParams.topMargin = dp(10);
        root.addView(commandField, fieldParams);

        Button run = button("تنفيذ الأمر", () -> execute(commandField.getText().toString()));
        root.addView(run, full());

        status = text("جاهز. اضغط الميكروفون وقل أمراً واضحاً.", 13, 0xFFB8C4E2, false);
        status.setPadding(0, dp(12), 0, dp(12));
        root.addView(status, full());

        Button setHome = button("اجعل NIDA الشاشة الرئيسية", this::requestHome);
        root.addView(setHome, full());

        TextView heading = text("تطبيقات هاتفك", 19, 0xFFF4F6FF, true);
        heading.setPadding(0, dp(22), 0, dp(8));
        root.addView(heading, full());

        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        String[] groups = {"الكل", "التواصل", "الألعاب", "الأدوات"};
        for (String group : groups) {
            Button f = button(group, () -> {
                category = group;
                renderApps();
            });
            f.setTextSize(11);
            f.setMinWidth(0);
            f.setPadding(dp(2), 0, dp(2), 0);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(44), 1f);
            p.setMargins(dp(2), 0, dp(2), 0);
            filters.addView(f, p);
        }
        root.addView(filters, full());

        TextView sort = text("الترتيب: أبجدي", 12, 0xFF9EACCA, false);
        sort.setPadding(0, dp(8), 0, dp(8));
        root.addView(sort, full());

        Button sortName = button("ترتيب أبجدي", () -> {
            sortMode = "name";
            sortApps();
            sort.setText("الترتيب: أبجدي");
            renderApps();
        });
        Button sortGroup = button("ترتيب حسب الفئة", () -> {
            sortMode = "group";
            sortApps();
            sort.setText("الترتيب: حسب الفئة");
            renderApps();
        });
        root.addView(sortName, full());
        root.addView(sortGroup, full());

        appList = new LinearLayout(this);
        appList.setOrientation(LinearLayout.VERTICAL);
        root.addView(appList, full());
        setContentView(scroll);
    }

    private void loadApps() {
        apps.clear();
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = getPackageManager().queryIntentActivities(query, 0);
        for (ResolveInfo info : found) {
            if (info.activityInfo == null) continue;
            String pkg = info.activityInfo.packageName;
            if (getPackageName().equals(pkg)) continue;
            String label = String.valueOf(info.loadLabel(getPackageManager()));
            apps.add(new AppEntry(label, pkg, info.loadIcon(getPackageManager()),
                    classify(label, pkg)));
        }
        sortApps();
    }

    private String classify(String label, String pkg) {
        String s = (label + " " + pkg).toLowerCase(Locale.ROOT);
        if (has(s, "whatsapp", "telegram", "messenger", "instagram", "facebook",
                "tiktok", "snapchat", "واتساب", "تيلي", "فيسبوك", "انستا")) return "التواصل";
        if (has(s, "game", "minecraft", "free fire", "pubg", "roblox", "لعبة")) return "الألعاب";
        return "الأدوات";
    }

    private boolean has(String value, String... choices) {
        for (String c : choices) if (value.contains(c)) return true;
        return false;
    }

    private void sortApps() {
        Collator collator = Collator.getInstance(new Locale("ar"));
        Comparator<AppEntry> cmp = (a, b) -> {
            if ("group".equals(sortMode)) {
                int g = a.group.compareTo(b.group);
                if (g != 0) return g;
            }
            return collator.compare(a.name, b.name);
        };
        Collections.sort(apps, cmp);
    }

    private void renderApps() {
        if (appList == null) return;
        appList.removeAllViews();
        int shown = 0;
        for (AppEntry app : apps) {
            if (!"الكل".equals(category) && !category.equals(app.group)) continue;
            shown++;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.setBackgroundColor(shown % 2 == 0 ? 0xFF121C31 : 0xFF0E1729);

            ImageView icon = new ImageView(this);
            icon.setImageDrawable(app.icon);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(40), dp(40));
            ip.setMargins(0, 0, dp(10), 0);
            row.addView(icon, ip);

            TextView name = text(app.name + "\n" + app.group, 14, 0xFFEAF0FF, false);
            row.addView(name, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button open = button("فتح", () -> launch(app.packageName));
            open.setTextSize(12);
            row.addView(open, new LinearLayout.LayoutParams(dp(68), dp(44)));
            LinearLayout.LayoutParams rp = full();
            rp.bottomMargin = dp(4);
            appList.addView(row, rp);
        }
        if (shown == 0) {
            TextView empty = text("لا توجد تطبيقات في هذه الفئة.", 13, 0xFF9EACCA, false);
            appList.addView(empty, full());
        }
    }

    private void launch(String pkg) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) {
            setStatus("لا يوجد اختصار تشغيل لهذا التطبيق.");
            return;
        }
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            setStatus("تم فتح التطبيق.");
        } catch (ActivityNotFoundException ex) {
            setStatus("تعذر فتح التطبيق.");
        }
    }

    private void listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_AUDIO);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            setStatus("خدمة التعرف على الكلام غير متاحة في الهاتف.");
            return;
        }
        try {
            if (recognizer != null) recognizer.destroy();
            if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
                recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
            } else {
                recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            }
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle b) { setStatus("أستمع الآن…"); }
                @Override public void onBeginningOfSpeech() { setStatus("تحدث الآن بوضوح."); }
                @Override public void onRmsChanged(float r) { }
                @Override public void onBufferReceived(byte[] b) { }
                @Override public void onEndOfSpeech() { setStatus("أحلّل الأمر…"); }
                @Override public void onError(int error) { setStatus("لم أتعرف على الأمر. حاول مرة أخرى."); }
                @Override public void onResults(Bundle b) {
                    ArrayList<String> results = b.getStringArrayList(RecognizerIntent.EXTRA_RESULTS);
                    if (results != null && !results.isEmpty()) {
                        String spoken = results.get(0);
                        commandField.setText(spoken);
                        execute(spoken);
                    } else setStatus("لم يصلني نص الأمر.");
                }
                @Override public void onPartialResults(Bundle b) { }
                @Override public void onEvent(int event, Bundle b) { }
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA");
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            recognizer.startListening(intent);
        } catch (Exception e) {
            setStatus("تعذر تشغيل التعرف الصوتي. تحقق من إذن الميكروفون.");
        }
    }

    private void execute(String raw) {
        String command = normalize(raw);
        if (command.isEmpty()) {
            setStatus("اكتب أمراً أو تحدث إلى NIDA.");
            return;
        }

        if (has(command, "رتب التطبيقات حسب الفئة", "رتب التطبيقات حسب التصنيف",
                "صنف التطبيقات", "نظم التطبيقات حسب الفئة")) {
            sortMode = "group";
            category = "الكل";
            sortApps();
            renderApps();
            setStatus("رتبت التطبيقات حسب الفئة داخل واجهة NIDA.");
            return;
        }
        if (has(command, "رتب التطبيقات", "رتب البرامج", "نظم التطبيقات", "رتبها ابجديا")) {
            sortMode = "name";
            category = "الكل";
            sortApps();
            renderApps();
            setStatus("رتبت التطبيقات أبجدياً داخل واجهة NIDA.");
            return;
        }
        if (has(command, "ارفع الصوت", "زود الصوت", "اعلي الصوت", "الصوت اعلى")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
            setStatus("رفعت مستوى صوت الوسائط.");
            return;
        }
        if (has(command, "اخفض الصوت", "قلل الصوت", "وطي الصوت", "الصوت اقل")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            setStatus("خفضت مستوى صوت الوسائط.");
            return;
        }
        if (has(command, "اكتم الصوت", "كتم الصوت", "اسكت الصوت")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
            setStatus("كتمت صوت الوسائط.");
            return;
        }
        if (has(command, "افتح الاعدادات", "افتح ضبط الهاتف", "اعدادات الهاتف")) {
            startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));
            setStatus("فتحت إعدادات الهاتف.");
            return;
        }
        if (has(command, "افتح الشاشة الرئيسية", "اذهب للرئيسية", "الرئيسية")) {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            startActivity(home);
            setStatus("طلبت فتح الشاشة الرئيسية.");
            return;
        }
        if (has(command, "اعرض كل التطبيقات", "اظهر كل التطبيقات", "كل التطبيقات")) {
            category = "الكل";
            renderApps();
            setStatus("أعرض كل التطبيقات.");
            return;
        }

        String target = command;
        String[] prefixes = {"يا نيدا", "من فضلك", "افتح تطبيق", "افتح", "شغل تطبيق",
                "شغل", "ابدأ", "open", "launch"};
        for (String prefix : prefixes) {
            if (target.startsWith(prefix)) {
                target = target.substring(prefix.length()).trim();
                break;
            }
        }
        if (target.isEmpty()) {
            setStatus("اذكر اسم التطبيق بعد كلمة افتح.");
            return;
        }
        AppEntry app = findApp(target);
        if (app != null) launch(app.packageName);
        else setStatus("لم أجد تطبيقاً باسم: " + target + ". استخدم الاسم الظاهر في القائمة.");
    }

    private AppEntry findApp(String target) {
        String q = normalize(target);
        String alias = alias(q);
        for (AppEntry app : apps) {
            String label = normalize(app.name);
            String pkg = app.packageName.toLowerCase(Locale.ROOT);
            if (label.contains(q) || q.contains(label) || pkg.contains(q)) return app;
            if (!alias.isEmpty() && (label.contains(alias) || pkg.contains(alias))) return app;
        }
        return null;
    }

    private String alias(String q) {
        if (has(q, "واتساب", "واتس", "whatsapp")) return "whatsapp";
        if (has(q, "يوتيوب", "youtube")) return "youtube";
        if (has(q, "انستغرام", "انستا", "instagram")) return "instagram";
        if (has(q, "تيليجرام", "تلغرام", "telegram")) return "telegram";
        if (has(q, "فيسبوك", "facebook")) return "facebook";
        if (has(q, "تيك توك", "tiktok")) return "tiktok";
        if (has(q, "كروم", "chrome")) return "chrome";
        if (has(q, "الكاميرا", "كاميرا", "camera")) return "camera";
        if (has(q, "المعرض", "الصور", "gallery", "photos")) return "gallery";
        return "";
    }

    private String normalize(String input) {
        if (input == null) return "";
        return input.toLowerCase(Locale.ROOT).trim()
                .replaceAll("[\\u064B-\\u065F\\u0670]", "")
                .replace("ـ", "")
                .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
                .replace('ى', 'ي')
                .replaceAll("[،,.!?؟؛:]+", " ")
                .replaceAll("\\s+", " ").trim();
    }

    private void requestHome() {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager roles = getSystemService(RoleManager.class);
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)
                    && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), REQUEST_HOME);
            } else if (roles != null && roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                setStatus("NIDA هو بالفعل تطبيق الشاشة الرئيسية.");
            } else setStatus("تعذر طلب صلاحية الشاشة الرئيسية.");
        } else {
            Intent chooser = new Intent(Intent.ACTION_MAIN);
            chooser.addCategory(Intent.CATEGORY_HOME);
            startActivity(chooser);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == REQUEST_AUDIO) {
            if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) listen();
            else setStatus("لم تمنح إذن الميكروفون.");
        }
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
        super.onDestroy();
    }

    private void setStatus(String message) {
        if (status != null) status.setText(message);
    }
}
