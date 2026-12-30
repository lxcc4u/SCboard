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
import java.util.HashMap;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
            name = name.replace('-', ' ');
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

    private static final Pattern WORD = Pattern.compile("(?<![\\p{L}\\p{N}@#/_.])\\p{L}+(?![\\p{L}\\p{N}@/_])(?!\\.\\p{L})");
    private static final Pattern MARKER = Pattern.compile("(?iu)(?<![\\p{L}\\p{N}@#/_.])(gw|gue|gak|nggak|enggak|bgt|banget+|udah|yg|gimana|kalo|aja+)(?![\\p{L}\\p{N}@/_])(?!\\.\\p{L})");
    private static final HashMap<String, String> SLANG = slang();

    private static HashMap<String, String> slang() {
        String pairs = "gw=saya gue=saya gua=saya lu=kamu lo=kamu elu=kamu lw=kamu gak=tidak ga=tidak gk=tidak nggak=tidak ngga=tidak enggak=tidak engga=tidak "
            + "gausah=tidak_usah gabisa=tidak_bisa gatau=tidak_tahu bgt=sekali banget=sekali udah=sudah udh=sudah dah=sudah blm=belum blom=belum "
            + "yg=yang dgn=dengan utk=untuk tuk=untuk krn=karena karna=karena tp=tapi tpi=tapi jd=jadi jg=juga jgn=jangan lg=lagi sm=sama ama=sama "
            + "dr=dari pd=pada dlm=dalam bs=bisa bsa=bisa aja=saja aj=saja kalo=kalau klo=kalau klu=kalau gimana=bagaimana gmn=bagaimana "
            + "knp=kenapa napa=kenapa emg=memang emang=memang gitu=begitu gtu=begitu gini=begini pengen=ingin pgn=ingin pingin=ingin "
            + "bikin=buat liat=lihat tau=tahu cuma=hanya cuman=hanya doang=saja bgmn=bagaimana skrg=sekarang skrang=sekarang bsk=besok "
            + "kmrn=kemarin kmren=kemarin org=orang trs=terus trus=terus msh=masih sdh=sudah byk=banyak bnyk=banyak sbg=sebagai "
            + "hrs=harus kyk=seperti kayak=seperti kek=seperti makasih=terima_kasih mksh=terima_kasih";
        HashMap<String, String> map = new HashMap<>();
        for (String pair : pairs.split(" ")) {
            int at = pair.indexOf('=');
            map.put(pair.substring(0, at), pair.substring(at + 1).replace('_', ' '));
        }
        return map;
    }

    private static String squeeze(String word) {
        int end = word.length();
        char last = word.charAt(end - 1);
        int run = 1;
        while (run < end && word.charAt(end - 1 - run) == last) run++;
        if (run >= 3 || run == 2 && "aiuthkpm".indexOf(last) >= 0) return word.substring(0, end - run + 1);
        return word;
    }

    static String tidy(String text) {
        Matcher m = WORD.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String word = m.group();
            boolean shout = word.length() > 1 && word.equals(word.toUpperCase(Locale.ROOT));
            if (!shout) {
                String base = squeeze(word.toLowerCase(Locale.ROOT));
                String plain = SLANG.get(base);
                String next = plain != null ? plain : base;
                if (!next.equalsIgnoreCase(word)) word = Character.isUpperCase(word.charAt(0)) ? cap(next) : next;
            }
            m.appendReplacement(out, Matcher.quoteReplacement(word));
        }
        m.appendTail(out);
        return out.toString();
    }

    static volatile String detected;

    static String translate(String text, String source, String target) throws IOException, JSONException {
        detected = null;
        if (source.equals("id") || source.equals("auto") && MARKER.matcher(text).find()) {
            text = tidy(text);
            source = "id";
        }
        try {
            return google("translate.googleapis.com", text, source, target);
        } catch (IOException | JSONException retry) {
            return google("translate.google.com", text, source, target);
        }
    }

    private static String google(String host, String text, String source, String target) throws IOException, JSONException {
        URL url = new URL("https://" + host + "/translate_a/single?client=gtx&sl=" + URLEncoder.encode(source, "UTF-8") + "&dt=t&tl=" + URLEncoder.encode(target, "UTF-8"));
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
