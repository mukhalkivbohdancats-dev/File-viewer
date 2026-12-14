package dev.mukhalkivbohdancats.fileviewer;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class IconChangerActivity extends Activity {
    private static final int PICK_IMAGE = 501;
    private Uri imageUri;
    private ApplicationInfo selectedApp;
    private ImageView preview;
    private TextView selectedLabel, rootLabel, compatibilityLabel;
    private LinearLayout appList;
    private final List<ApplicationInfo> apps = new ArrayList<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
        loadApps();
        checkRoot();
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String value, float size) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(0xffedf2ff);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private Button button(String value) {
        Button b = new Button(this);
        b.setText(value);
        return b;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(22), dp(18), dp(24));
        page.setBackgroundColor(0xff0b1020);
        scroll.addView(page);

        TextView title = text("IconChanger", 27);
        title.setTypeface(null, 1);
        page.addView(title);
        TextView intro = text("Вибери власне зображення та програму. Застосунок перевірить можливість створити окремий ярлик.", 14);
        intro.setTextColor(0xffaab8d2);
        page.addView(intro);

        Button choose = button("Вибрати зображення PNG / JPG / WEBP");
        page.addView(choose);
        choose.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            startActivityForResult(i, PICK_IMAGE);
        });

        preview = new ImageView(this);
        preview.setBackgroundColor(0xff17233a);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(dp(112), dp(112));
        imageParams.gravity = Gravity.CENTER_HORIZONTAL;
        imageParams.topMargin = dp(10);
        imageParams.bottomMargin = dp(10);
        page.addView(preview, imageParams);

        selectedLabel = text("Зображення не вибрано", 14);
        selectedLabel.setTextColor(0xffaab8d2);
        page.addView(selectedLabel);

        rootLabel = text("KernelSU: перевірка…", 14);
        page.addView(rootLabel);

        compatibilityLabel = text("Важливо: Android не має універсального API для заміни іконки стороннього пакета в усіх системних місцях. Цей застосунок не перепаковує APK і не змінює системні файли.", 14);
        compatibilityLabel.setTextColor(0xffffd28a);
        page.addView(compatibilityLabel);

        page.addView(text("Встановлені програми", 19));
        appList = new LinearLayout(this);
        appList.setOrientation(LinearLayout.VERTICAL);
        page.addView(appList);

        Button create = button("Створити ярлик із новою іконкою");
        page.addView(create);
        create.setOnClickListener(v -> createShortcut());

        TextView note = text("Ярлик — окрема піктограма на робочому столі. Оригінальна іконка програми в налаштуваннях, списку останніх програм та інших лаунчерах залишиться незмінною. Root-доступ не використовується для запису в системні розділи.", 13);
        note.setTextColor(0xffaab8d2);
        page.addView(note);

        setContentView(scroll);
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> found = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        for (ApplicationInfo app : found) {
            if ((app.flags & ApplicationInfo.FLAG_SYSTEM) == 0
                    && !getPackageName().equals(app.packageName)) apps.add(app);
        }
        Collections.sort(apps, new Comparator<ApplicationInfo>() {
            @Override public int compare(ApplicationInfo a, ApplicationInfo b) {
                return pm.getApplicationLabel(a).toString().compareToIgnoreCase(pm.getApplicationLabel(b).toString());
            }
        });
        for (final ApplicationInfo app : apps) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(7), dp(8), dp(7));
            row.setBackgroundColor(0xff141c2f);

            ImageView icon = new ImageView(this);
            try { icon.setImageDrawable(pm.getApplicationIcon(app)); } catch (Exception ignored) {}
            row.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));

            TextView label = text(pm.getApplicationLabel(app).toString() + "\n" + app.packageName, 13);
            label.setPadding(dp(12), dp(4), dp(4), dp(4));
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));

            row.setOnClickListener(v -> {
                selectedApp = app;
                selectedLabel.setText("Вибрано: " + pm.getApplicationLabel(app));
                for (int i = 0; i < appList.getChildCount(); i++) {
                    appList.getChildAt(i).setBackgroundColor(0xff141c2f);
                }
                row.setBackgroundColor(0xff293b63);
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(5);
            appList.addView(row, params);
        }
    }

    private void checkRoot() {
        new Thread(() -> {
            String result = "Root не підтверджено";
            try {
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
                byte[] buffer = new byte[512];
                int n = p.getInputStream().read(buffer);
                int code = p.waitFor();
                String output = n > 0 ? new String(buffer, 0, n).trim() : "";
                if (code == 0 && output.contains("uid=0")) result = "KernelSU / su: root-доступ надано";
                else if (code != 0) result = "Root-доступ не надано або запит відхилено";
            } catch (Exception e) {
                result = "su недоступний: root не виявлено";
            }
            final String status = result;
            runOnUiThread(() -> rootLabel.setText(status));
        }).start();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_IMAGE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            imageUri = data.getData();
            try (InputStream in = getContentResolver().openInputStream(imageUri)) {
                Bitmap bitmap = BitmapFactory.decodeStream(in);
                if (bitmap == null) throw new IllegalArgumentException("Непідтримуване зображення");
                preview.setImageBitmap(bitmap);
                selectedLabel.setText("Зображення вибрано: " + imageUri.getLastPathSegment());
            } catch (Exception e) {
                imageUri = null;
                Toast.makeText(this, "Не вдалося прочитати зображення", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void createShortcut() {
        if (imageUri == null || selectedApp == null) {
            Toast.makeText(this, "Спочатку вибери зображення та програму", Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT < 26) {
            Toast.makeText(this, "Закріплені ярлики підтримуються з Android 8", Toast.LENGTH_LONG).show();
            return;
        }
        try (InputStream in = getContentResolver().openInputStream(imageUri)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in);
            if (bitmap == null) throw new IllegalArgumentException("Зображення не читається");
            PackageManager pm = getPackageManager();
            Intent launch = pm.getLaunchIntentForPackage(selectedApp.packageName);
            if (launch == null) {
                Toast.makeText(this, "У програми немає доступної дії запуску", Toast.LENGTH_LONG).show();
                return;
            }
            String label = pm.getApplicationLabel(selectedApp).toString();
            String id = "icon-" + selectedApp.packageName.replace('.', '-');
            ShortcutInfo shortcut = new ShortcutInfo.Builder(this, id)
                    .setShortLabel(label)
                    .setLongLabel(label)
                    .setIcon(Icon.createWithBitmap(bitmap))
                    .setIntent(launch)
                    .build();
            ShortcutManager manager = getSystemService(ShortcutManager.class);
            if (manager != null && manager.isRequestPinShortcutSupported()) {
                manager.requestPinShortcut(shortcut, null);
                Toast.makeText(this, "Запит на додавання ярлика надіслано лаунчеру", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "Цей лаунчер не підтримує закріплення ярликів", Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Помилка: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
