package com.scboard;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;

final class Translator {
    static final String CODES = "af sq am ar hy as ay az bm eu be bn bho bs bg ca ceb ny zh-CN zh-TW co hr cs da dv doi nl en eo et ee tl fi fr fy gl ka de el gn gu ht ha haw iw hi hmn hu is ig ilo id ga it ja jw kn kk km rw gom ko kri ku ckb ky lo la lv ln lt lg lb mk mai mg ms ml mt mi mr mni-Mtei lus mn my ne no or om ps fa pl pt pa qu ro ru sm sa gd nso sr st sn sd si sk sl so es su sw sv tg ta tt te th ti ts tr tk ak uk ur ug uz vi cy xh yi yo zu ace ach aa alz av awa bal bci ba ban btx bts bbc bem bew bik br bua yue ch ce chk cv crh fa-AF din dov dyu dz fo fj fon fur ff gaa cnh hil hrx iba jam kac kl kr pam kha cg ktu trp kv lij li lmo luo mad mak mam gv mh mwr mfe chm min nhe new nus oc os pag pap pt-PT kek rom rn se sg sat crs shn scn szl sus ss ty bo tiv tpi to tn tcy tum tyv udm ve vec war wo sah yua zap";

    static final class Lang {
        final String code, name;

        Lang(String code, String name) {
            this.code = code;
            this.name = name;
        }
    }

    private static ArrayList<Lang> cache;

    static String fix(String code) {
        if (code.equals("jw")) return "jv";
        if (code.equals("iw")) return "he";
        return code;
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase() + s.substring(1);
    }

    private static String ui = "en";

    static synchronized void use(String code) {
        if (code.equals(ui)) return;
        ui = code;
        cache = null;
    }

    static synchronized ArrayList<Lang> languages() {
        if (cache != null) return cache;
        ArrayList<Lang> list = new ArrayList<>();
        for (String code : CODES.split(" ")) {
            Locale l = Locale.forLanguageTag(fix(code));
            String name = cap(l.getDisplayName(Locale.forLanguageTag(ui)));
            if (name.isEmpty()) name = code;
            list.add(new Lang(code, name));
        }
        Collections.sort(list, (a, b) -> a.name.compareToIgnoreCase(b.name));
        cache = list;
        return list;
    }

    static String nameOf(String code) {
        if (code.equals("auto")) {
            int at = java.util.Arrays.asList("en", "id", "fr", "es", "ja", "ru", "zh", "ar").indexOf(ui);
            return new String[]{"Auto detect", "Deteksi otomatis", "Détection auto", "Detectar idioma", "自動検出", "Автоопределение", "自动检测", "اكتشاف تلقائي"}[Math.max(0, at)];
        }
        for (Lang l : languages()) if (l.code.equalsIgnoreCase(code)) return l.name;
        String base = code.split("-")[0];
        base = base.equals("iw") ? "he" : base.equals("he") ? "iw" : base.equals("jw") ? "jv" : base.equals("in") ? "id" : base;
        for (Lang l : languages()) if (l.code.equals(base) || l.code.startsWith(base + "-")) return l.name;
        return code;
    }

    static volatile String detected;

    static String translate(String text, String source, String target) throws IOException, JSONException {
        detected = null;
        try {
            return google(text, source, target);
        } catch (IOException | JSONException first) {
            if (text.length() > 500) throw first;
            URL url = new URL("https://api.mymemory.translated.net/get?langpair=" + (source.equals("auto") ? "Autodetect" : URLEncoder.encode(source, "UTF-8")) + "%7C" + URLEncoder.encode(target, "UTF-8") + "&q=" + URLEncoder.encode(text, "UTF-8"));
            HttpURLConnection h = (HttpURLConnection) url.openConnection();
            h.setConnectTimeout(8000);
            h.setReadTimeout(10000);
            try (java.util.Scanner in = new java.util.Scanner(h.getInputStream(), "UTF-8")) {
                org.json.JSONObject o = new org.json.JSONObject(in.useDelimiter("\\A").next());
                if (o.optInt("responseStatus") != 200) throw first;
                org.json.JSONObject data = o.getJSONObject("responseData");
                String guess = data.optString("detectedLanguage", "");
                if (source.equals("auto") && !guess.isEmpty() && !guess.equals("null")) detected = guess;
                return data.getString("translatedText");
            } finally {
                h.disconnect();
            }
        }
    }

    private static String google(String text, String source, String target) throws IOException, JSONException {
        URL url = new URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=" + URLEncoder.encode(source, "UTF-8") + "&dt=t&tl=" + URLEncoder.encode(target, "UTF-8"));
        HttpURLConnection h = (HttpURLConnection) url.openConnection();
        try {
            h.setConnectTimeout(8000);
            h.setReadTimeout(10000);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            try (OutputStream send = h.getOutputStream()) {
                send.write(("q=" + URLEncoder.encode(text, "UTF-8")).getBytes("UTF-8"));
            }
            if (h.getResponseCode() != 200) throw new IOException("http " + h.getResponseCode());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = h.getInputStream()) {
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            }
            JSONArray root = new JSONArray(out.toString("UTF-8"));
            detected = root.optString(2, null);
            JSONArray parts = root.getJSONArray(0);
            StringBuilder joined = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                JSONArray p = parts.getJSONArray(i);
                if (!p.isNull(0)) joined.append(p.getString(0));
            }
            if (joined.length() == 0) throw new IOException("empty");
            return joined.toString();
        } finally {
            h.disconnect();
        }
    }
}
