package com.scboard;

import android.content.Context;
import android.icu.text.Transliterator;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;

final class Pinyin {
    private static final String[][] EXTRA = {
        {"\u4e86", "le"}, {"\u7684", "de"}, {"\u5730", "de"}, {"\u5f97", "de"}, {"\u5f97", "dei"}, {"\u90fd", "dou"}, {"\u8fd8", "hai"},
        {"\u884c", "hang"}, {"\u957f", "zhang"}, {"\u91cd", "chong"}, {"\u4e50", "yue"}, {"\u89c9", "jiao"}, {"\u7740", "zhe"}
    };
    private final ArrayList<String[]> words = new ArrayList<>(), chars = new ArrayList<>();
    private boolean ready;

    private static String key(Transliterator latin, String text) {
        String s = Normalizer.normalize(latin.transliterate(text), Normalizer.Form.NFD).replace("u\u0308", "v");
        return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z]", "");
    }

    private void load(Context c) {
        if (ready) return;
        ready = true;
        Transliterator latin = Transliterator.getInstance("Han-Latin");
        try (BufferedReader in = new BufferedReader(new InputStreamReader(c.getAssets().open("zhwords.txt"), "UTF-8"))) {
            String line;
            while ((line = in.readLine()) != null) {
                int at = line.indexOf(':');
                if (at > 0) words.add(new String[]{line.substring(at + 1), line.substring(0, at)});
                else if (!line.isEmpty()) words.add(new String[]{key(latin, line), line});
            }
        } catch (java.io.IOException ignored) {
        }
        for (String[] x : EXTRA) chars.add(new String[]{x[1], x[0]});
        try (BufferedReader in = new BufferedReader(new InputStreamReader(c.getAssets().open("zhchars.txt"), "UTF-8"))) {
            String all = in.readLine();
            for (int i = 0; all != null && i < all.length(); i++) {
                String one = all.substring(i, i + 1);
                chars.add(new String[]{key(latin, one), one});
            }
        } catch (java.io.IOException ignored) {
        }
    }

    private static void add(LinkedHashMap<String, Integer> out, ArrayList<String[]> from, String typed, int used, boolean prefix) {
        for (String[] x : from) {
            if (prefix ? x[0].startsWith(typed) : x[0].equals(typed)) out.putIfAbsent(x[1], used);
        }
    }

    static boolean zhuyin(char c) {
        return c >= '\u3105' && c <= '\u3129';
    }

    private static final String INITIALS = "ㄅㄆㄇㄈㄉㄊㄋㄌㄍㄎㄏㄐㄑㄒㄓㄔㄕㄖㄗㄘㄙ";
    private static final String[] INITIAL = {"b", "p", "m", "f", "d", "t", "n", "l", "g", "k", "h", "j", "q", "x", "zh", "ch", "sh", "r", "z", "c", "s"};
    private static final String FINALS = "ㄚㄛㄜㄝㄞㄟㄠㄡㄢㄣㄤㄥㄦ";
    private static final String[] FINAL = {"a", "o", "e", "e", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "er"};

    private static String vowel(String initial, char medial, String end) {
        if (medial == 0) return end;
        boolean alone = initial.isEmpty();
        if (medial == 'ㄧ') {
            if (end.isEmpty()) return alone ? "yi" : "i";
            if (end.equals("en")) return alone ? "yin" : "in";
            if (end.equals("eng")) return alone ? "ying" : "ing";
            if (end.equals("ou")) return alone ? "you" : "iu";
            return (alone ? "y" : "i") + end;
        }
        if (medial == 'ㄨ') {
            if (end.isEmpty()) return alone ? "wu" : "u";
            if (end.equals("eng")) return alone ? "weng" : "ong";
            if (!alone && end.equals("ei")) return "ui";
            if (!alone && end.equals("en")) return "un";
            return (alone ? "w" : "u") + end;
        }
        String u = alone ? "yu" : initial.equals("n") || initial.equals("l") ? "v" : "u";
        if (end.equals("en")) return u + "n";
        if (end.equals("eng")) return alone ? "yong" : "iong";
        return u + end;
    }

    synchronized LinkedHashMap<String, Integer> find(Context c, String typed) {
        boolean bopomofo = false;
        for (int i = 0; i < typed.length(); i++) bopomofo |= zhuyin(typed.charAt(i));
        if (!bopomofo) return match(c, typed);
        StringBuilder latin = new StringBuilder();
        ArrayList<int[]> ends = new ArrayList<>();
        int i = 0, n = typed.length();
        while (i < n) {
            String initial = "", end = "";
            char medial = 0;
            int at = INITIALS.indexOf(typed.charAt(i));
            if (at >= 0) {
                initial = INITIAL[at];
                i++;
            }
            if (i < n && typed.charAt(i) >= 'ㄧ' && typed.charAt(i) <= 'ㄩ') medial = typed.charAt(i++);
            if (i < n && FINALS.indexOf(typed.charAt(i)) >= 0) end = FINAL[FINALS.indexOf(typed.charAt(i++))];
            if (initial.isEmpty() && medial == 0 && end.isEmpty()) latin.append(typed.charAt(i++));
            else {
                latin.append(initial).append(vowel(initial, medial, end));
                if (medial == 0 && end.isEmpty() && at >= 14) latin.append('i');
            }
            ends.add(new int[]{latin.length(), i});
        }
        LinkedHashMap<String, Integer> out = new LinkedHashMap<>();
        for (java.util.Map.Entry<String, Integer> x : match(c, latin.toString()).entrySet()) {
            for (int[] e : ends) {
                if (e[0] < x.getValue()) continue;
                out.put(x.getKey(), e[1]);
                break;
            }
        }
        return out;
    }

    private LinkedHashMap<String, Integer> match(Context c, String typed) {
        load(c);
        LinkedHashMap<String, Integer> out = new LinkedHashMap<>();
        if (typed.isEmpty()) return out;
        String s = typed.toLowerCase(java.util.Locale.ROOT);
        int n = s.length();
        add(out, words, s, n, false);
        add(out, chars, s, n, false);
        add(out, words, s, n, true);
        for (int i = n - 1; i > 0; i--) {
            add(out, words, s.substring(0, i), i, false);
            add(out, chars, s.substring(0, i), i, false);
        }
        add(out, chars, s, n, true);
        return out;
    }
}
