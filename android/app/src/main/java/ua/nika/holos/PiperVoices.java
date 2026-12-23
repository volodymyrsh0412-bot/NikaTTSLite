package ua.nika.holos;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Версія 16: легкі голоси (VITS). Кожна мова має свій вибраний голос: українська, російська, англійська.
 * Версія 17: лише власні голоси «Ніка», навчені для Ніки. Версія 18: знову й готові голоси Piper (Лада, Тетяна, Микита…). Файли (модель .onnx і налаштування .onnx.json) bat кладе в
 * репозиторій оновлень (реліз voices), телефон завантажує вибраний голос один раз. Старі голоси видаляються самі.
 */
final class PiperVoices {
    static final String UK = "uk", RU = "ru", EN = "en";
    static final String[] LANGS = {UK, RU, EN};
    static final String TAG = "voices";

    static final class PV {
        final String id, lang, name, kind, file;
        final int speaker, sizeMb;
        /** Версія 18: шлях готового голосу Piper на huggingface (без .onnx); null — власний голос «Ніка». */
        final String src;

        PV(String id, String lang, String name, String kind, String file, int speaker, int sizeMb) {
            this(id, lang, name, kind, file, speaker, sizeMb, null);
        }

        PV(String id, String lang, String name, String kind, String file, int speaker, int sizeMb, String src) {
            this.id = id; this.lang = lang; this.name = name; this.kind = kind; this.file = file;
            this.speaker = speaker; this.sizeMb = sizeMb; this.src = src;
        }

        String url() { return src != null ? HF + src + ".onnx" : Store.rel(TAG, file + ".onnx"); }
        String cfgUrl() { return src != null ? HF + src + ".onnx.json" : Store.rel(TAG, file + ".onnx.json"); }
        /** Версія 18: стиснений (int8) файл моделі, його готує збірка voices.yml у реліз voices8 репозиторію коду. */
        String url8() { return "https://github.com/" + BuildConfig.UPDATE_REPO.replace("-updates", "") + "/releases/download/" + TAG8 + "/" + file + Q8 + ".onnx"; }
        /** Розмір стисненого файла (приблизно чверть). */
        int size8() { return Math.max(6, sizeMb * 3 / 10); }
    }

    static final String HF = "https://huggingface.co/rhasspy/piper-voices/resolve/main/";
    static final String TAG8 = "voices8", Q8 = "-int8";
    static final String UTTS = "uk_UA-ukrainian_tts-medium";

    /** Версія 18: крім «Ніки» — готові голоси Piper. «Лада, швидка» (x_low) — найшвидша для слабких телефонів. */
    static final PV[] ALL = {
            new PV("n-uk", UK, "Ніка", "female", "nika-uk", -1, 61),
            new PV("p-lada-x", UK, "Лада, швидка", "female", "uk_UA-lada-x_low", -1, 20, "uk/uk_UA/lada/x_low/uk_UA-lada-x_low"),
            new PV("p-lada", UK, "Лада", "female", "uk_UA-lada-medium", -1, 63, "uk/uk_UA/lada/medium/uk_UA-lada-medium"),
            new PV("p-tetiana", UK, "Тетяна", "female", UTTS, 2, 77, "uk/uk_UA/ukrainian_tts/medium/" + UTTS),
            new PV("p-mykyta", UK, "Микита", "male", UTTS, 1, 77, "uk/uk_UA/ukrainian_tts/medium/" + UTTS),
            new PV("p-lada2", UK, "Лада друга", "female", UTTS, 0, 77, "uk/uk_UA/ukrainian_tts/medium/" + UTTS),
            new PV("n-ru", RU, "Ника", "female", "nika-ru", -1, 61),
            new PV("p-irina", RU, "Ірина", "female", "ru_RU-irina-medium", -1, 63, "ru/ru_RU/irina/medium/ru_RU-irina-medium"),
            new PV("p-natasha", RU, "Наташа", "female", "ru_RU-natasha-medium", -1, 63, "ru/ru_RU/natasha/medium/ru_RU-natasha-medium"),
            new PV("p-denis", RU, "Денис", "male", "ru_RU-denis-medium", -1, 63, "ru/ru_RU/denis/medium/ru_RU-denis-medium"),
            new PV("p-dmitri", RU, "Дмитро", "male", "ru_RU-dmitri-medium", -1, 63, "ru/ru_RU/dmitri/medium/ru_RU-dmitri-medium"),
            new PV("p-ruslan", RU, "Руслан", "male", "ru_RU-ruslan-medium", -1, 63, "ru/ru_RU/ruslan/medium/ru_RU-ruslan-medium"),
            new PV("n-en", EN, "Nika", "female", "nika-en", -1, 61),
            new PV("p-amy", EN, "Amy", "female", "en_US-amy-low", -1, 63, "en/en_US/amy/low/en_US-amy-low"),
            new PV("p-kathleen", EN, "Kathleen", "female", "en_US-kathleen-low", -1, 63, "en/en_US/kathleen/low/en_US-kathleen-low"),
            new PV("p-danny", EN, "Danny", "male", "en_US-danny-low", -1, 63, "en/en_US/danny/low/en_US-danny-low"),
    };

    /** Версія 18: слабкий телефон — 32-бітний процесор або до 3,3 ГБ пам'яті. */
    static boolean weak(Context c) {
        try {
            if (Build.SUPPORTED_64_BIT_ABIS.length == 0) return true;
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            return mi.totalMem > 0 && mi.totalMem < 3_300_000_000L;
        } catch (Exception e) {
            return false;
        }
    }

    /** Версія 18: стиснені голоси (int8) — швидше і менше пам'яті. За замовчуванням увімкнено на слабких телефонах. */
    static boolean int8(Context c) {
        return prefs(c).getBoolean("piper_int8", weak(c));
    }

    /**
     * Ніка TTS 7: мультиголос — один голос на три мови (тембр англійського «Ніка»). Один файл для всіх мов; для кожної
     * мови свій «голос» (id), щоб швидкість, тон і гучність можна було ставити окремо.
     */
    static final String MULTI_FILE = "nika-multi";
    static final PV MULTI = new PV("n-multi", UK, "Ніка мульти", "female", MULTI_FILE, -1, 61);

    static PV multiFor(String lang) {
        return new PV("n-multi-" + lang, lang, "Ніка мульти", "female", MULTI_FILE, -1, 61);
    }

    static boolean isMulti(PV v) {
        return v != null && MULTI_FILE.equals(v.file);
    }

    private PiperVoices() { }

    static PV byId(String id) {
        if (id == null) return null;
        for (PV v : ALL) if (v.id.equals(id)) return v;
        return null;
    }

    static List<PV> of(String lang) {
        List<PV> out = new ArrayList<>();
        for (PV v : ALL) if (v.lang.equals(lang)) out.add(v);
        return out;
    }

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "piper");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static File full(Context c, PV v) { return new File(dir(c), v.file + ".onnx"); }
    static File small(Context c, PV v) { return new File(dir(c), v.file + Q8 + ".onnx"); }

    /** Файл моделі: потрібний за налаштуванням, а якщо його ще немає — той, що є. */
    static File model(Context c, PV v) {
        File want = int8(c) ? small(c, v) : full(c, v);
        File other = int8(c) ? full(c, v) : small(c, v);
        return !want.exists() && other.exists() ? other : want;
    }

    /** Інший файл того самого голосу (якщо стиснений не відкрився). */
    static File other(Context c, PV v, File f) {
        return f.getName().endsWith(Q8 + ".onnx") ? full(c, v) : small(c, v);
    }

    static File cfg(Context c, PV v) { return new File(dir(c), v.file + ".onnx.json"); }

    static boolean have(Context c, PV v) {
        return v != null && cfg(c, v).exists() && (full(c, v).exists() || small(c, v).exists());
    }

    /** Чи є саме той файл, який потрібен за налаштуванням «стиснені голоси». */
    static boolean haveWanted(Context c, PV v) {
        return v != null && cfg(c, v).exists() && (int8(c) ? small(c, v) : full(c, v)).exists();
    }

    static int sizeOf(Context c, PV v) { return int8(c) ? v.size8() : v.sizeMb; }

    /** Вибраний голос мови (навіть якщо ще не завантажений); за замовчуванням перший у списку. */
    static PV chosen(Context c, String lang) {
        PV v = byId(prefs(c).getString("piper_" + lang, null));
        if (v != null && v.lang.equals(lang)) return v;
        // Версія 18: на слабкому телефоні, де ще нема голосу «Ніка», українська за замовчуванням — «Лада, швидка».
        if (UK.equals(lang) && !have(c, of(lang).get(0)) && weak(c)) {
            PV fast = byId("p-lada-x");
            if (fast != null) return fast;
        }
        return of(lang).get(0);
    }

    /** Голос мови, який можна вже говорити: вибраний, а якщо його нема — будь-який завантажений цієї мови. */
    static PV usable(Context c, String lang) {
        PV v = chosen(c, lang);
        if (have(c, v)) return v;
        for (PV x : of(lang)) if (have(c, x)) return x;
        return null;
    }

    static void choose(Context c, PV v) {
        prefs(c).edit().putString("piper_" + v.lang, v.id).apply();
    }

    /** Рушій: легкі голоси (Piper) чи живий важкий (StyleTTS2). За замовчуванням легкі. */
    static boolean on(Context c) {
        return true; // Ніка TTS: лише голоси «Ніка», важкий StyleTTS2 прибрано
    }

    static void setOn(Context c, boolean piper) {
        prefs(c).edit().putString("engine", piper ? "piper" : "styletts").apply();
    }

    static String kindLabel(Context c, PV v) {
        return "female".equals(v.kind) ? c.getString(R.string.kind_female) : c.getString(R.string.kind_male);
    }

    static String langLabel(Context c, String lang) {
        if (RU.equals(lang)) return c.getString(R.string.lang_ru);
        if (EN.equals(lang)) return c.getString(R.string.lang_en);
        return c.getString(R.string.lang_uk);
    }

    private static volatile boolean running = false;

    static boolean running() { return running; }

    /** Завантажити файли голосу (потрібний варіант; якщо файл спільний для кількох голосів і вже є — нічого не качати). */
    static void download(Context ctx, PV v, Store.Progress p) {
        final Context c = ctx.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        if (haveWanted(c, v)) {
            main.post(() -> p.onDone(true, null));
            return;
        }
        if (running) return;
        running = true;
        new Thread(() -> {
            String err = null;
            try {
                fetchSync(c, v, (pct, d, t) -> main.post(() -> p.onProgress(pct, d, t)));
            } catch (Exception e) {
                err = String.valueOf(e.getMessage());
                if (err.contains("404")) err = c.getString(R.string.err_voice_not_added, v.name);
            }
            running = false;
            final String fe = err;
            main.post(() -> p.onDone(fe == null, fe));
        }).start();
    }

    /**
     * Версія 18: завантаження в цьому потоці. Стиснений файл — з релізу voices8; якщо його там ще немає (збірка
     * голосів не пройшла), береться звичайний.
     */
    static void fetchSync(Context c, PV v, Store.Tick tick) throws Exception {
        try {
            if (!cfg(c, v).exists()) Store.fetch(c, v.cfgUrl(), cfg(c, v), (pct, d, t) -> { });
            if (int8(c)) {
                try {
                    Store.fetch(c, v.url8(), small(c, v), tick);
                    PiperEngine.forget(v.file);
                    Journal.add(c, "голос " + v.id + " завантажено, стиснений");
                    return;
                } catch (Exception e) {
                    Journal.add(c, "стисненого голосу " + v.id + " немає (" + e.getMessage() + "), беру звичайний");
                    if (full(c, v).exists()) return;
                }
            }
            Store.fetch(c, v.url(), full(c, v), tick);
            PiperEngine.forget(v.file);
            Journal.add(c, "голос " + v.id + " завантажено");
        } catch (Exception e) {
            if (!full(c, v).exists() && !small(c, v).exists()) cfg(c, v).delete();
            Journal.add(c, "голос " + v.id + " не завантажено: " + e);
            throw e;
        }
    }

    /** Версія 18: після перемикання «стиснені голоси» — докачати потрібні файли вибраних голосів, по черзі. */
    static void fetchChosen(Context ctx, Runnable done) {
        final Context c = ctx.getApplicationContext();
        if (running) return;
        running = true;
        new Thread(() -> {
            for (String l : LANGS) {
                if (!Lang.enabled(c, l)) continue;
                PV v = usable(c, l);
                if (v == null || haveWanted(c, v)) continue;
                try { fetchSync(c, v, (pct, d, t) -> { }); } catch (Exception ignored) { }
            }
            running = false;
            if (done != null) new Handler(Looper.getMainLooper()).post(done);
        }).start();
    }

    /** Версія 17: видалити файли старих голосів (не «Ніка»). Повертає звільнені байти. */
    static long deleteOld(Context c) {
        if (running) return 0;
        List<String> keep = new ArrayList<>();
        for (PV v : ALL) keep.add(v.file);
        keep.add(MULTI_FILE);
        long freed = 0;
        File[] fs = dir(c).listFiles();
        if (fs == null) return 0;
        for (File f : fs) {
            String n = f.getName();
            String base = n.endsWith(".onnx.json") ? n.substring(0, n.length() - 10)
                    : n.endsWith(".onnx") ? n.substring(0, n.length() - 5)
                    : n.endsWith(".part") ? "" : null;
            if (base != null && base.endsWith(Q8)) base = base.substring(0, base.length() - Q8.length());
            if (base != null && !keep.contains(base)) {
                freed += f.length();
                f.delete();
                PiperEngine.forget(base);
            }
        }
        if (freed > 0) Journal.add(c, "старі голоси видалено, звільнено " + (freed / 1048576) + " МБ");
        return freed;
    }

    /** Видалити файли голосів, яких зараз не вибрано в жодній мові. Повертає звільнені байти. */
    static long deleteUnused(Context c) {
        List<String> keep = new ArrayList<>();
        for (String l : LANGS) keep.add(chosen(c, l).file);
        if (Mix.multiUsed(c)) keep.add(MULTI_FILE);
        long freed = 0;
        File[] fs = dir(c).listFiles();
        if (fs == null) return 0;
        for (File f : fs) {
            String n = f.getName();
            String base = n.endsWith(".onnx.json") ? n.substring(0, n.length() - 10) : n.endsWith(".onnx") ? n.substring(0, n.length() - 5) : null;
            if (base != null && base.endsWith(Q8)) base = base.substring(0, base.length() - Q8.length());
            if (base != null && !keep.contains(base)) {
                freed += f.length();
                f.delete();
                PiperEngine.forget(base);
            }
        }
        return freed;
    }

    /** Ніка TTS 7: видалити файли мультиголосу. Повертає звільнені байти. */
    static long deleteMulti(Context c) {
        if (running) return 0;
        long freed = full(c, MULTI).length() + small(c, MULTI).length() + cfg(c, MULTI).length();
        full(c, MULTI).delete();
        small(c, MULTI).delete();
        cfg(c, MULTI).delete();
        PiperEngine.forget(MULTI_FILE);
        if (freed > 0) Journal.add(c, "мультиголос видалено, звільнено " + (freed / 1048576) + " МБ");
        return freed;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
    }
}
