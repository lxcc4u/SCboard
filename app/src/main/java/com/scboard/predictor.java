package com.scboard;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Predictor {
    private final Context ctx;
    private final File file;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final HashMap<String, Float> base = new HashMap<>();
    private final HashSet<String> idSet = new HashSet<>();
    private final HashSet<String> enSet = new HashSet<>();
    private final HashMap<String, ArrayList<String>> seedBi = new HashMap<>();
    private final HashMap<String, Integer> uni = new HashMap<>();
    private final HashMap<String, HashMap<String, Integer>> bi = new HashMap<>();
    private final ArrayList<String> recent = new ArrayList<>();
    private String[] words = new String[0];
    private volatile boolean ready;
    private volatile String lang;
    private final HashSet<String> other = new HashSet<>();
    private boolean dirty;

    Predictor(Context c) {
        ctx = c.getApplicationContext();
        file = new File(ctx.getFilesDir(), "learn.txt");
        lang = ctx.getSharedPreferences("l", Context.MODE_PRIVATE).getString("kb_now", "en");
        io.execute(this::load);
    }

    void use(String code) {
        if (code.equals(lang)) return;
        lang = code;
        ready = false;
        io.execute(this::load);
    }

    synchronized boolean foreign(String word) {
        String w = word.toLowerCase(java.util.Locale.ROOT);
        return other.contains(w) && !base.containsKey(w);
    }

    private void load() {
        HashMap<String, Float> b = new HashMap<>();
        HashSet<String> ids = new HashSet<>(), ens = new HashSet<>();
        HashMap<String, ArrayList<String>> sb = new HashMap<>();
        String now = lang;
        HashSet<String> foreignWords = new HashSet<>();
        readWords("words" + now + ".txt", b, now.equals("id") ? ids : now.equals("en") ? ens : new HashSet<>());
        if (now.equals("id") || now.equals("en")) {
            readBigrams("bigrams" + now + ".txt", sb);
            readWords(now.equals("en") ? "wordsid.txt" : "wordsen.txt", new HashMap<>(), foreignWords);
        }
        HashMap<String, Integer> u = new HashMap<>();
        HashMap<String, HashMap<String, Integer>> bb = new HashMap<>();
        readLearned(u, bb);
        synchronized (this) {
            base.clear();
            idSet.clear();
            enSet.clear();
            seedBi.clear();
            other.clear();
            other.addAll(foreignWords);
            base.putAll(b);
            idSet.addAll(ids);
            enSet.addAll(ens);
            seedBi.putAll(sb);
            for (Map.Entry<String, Integer> e : u.entrySet()) uni.putIfAbsent(e.getKey(), e.getValue());
            for (Map.Entry<String, HashMap<String, Integer>> e : bb.entrySet()) bi.putIfAbsent(e.getKey(), e.getValue());
            HashSet<String> all = new HashSet<>(base.keySet());
            all.addAll(uni.keySet());
            words = all.toArray(new String[0]);
            ready = true;
        }
    }

    private void readWords(String name, HashMap<String, Float> out, HashSet<String> set) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(ctx.getAssets().open(name), "UTF-8"))) {
            int rank = 0;
            String line;
            while ((line = r.readLine()) != null) {
                for (String w : line.trim().split("\\s+")) {
                    if (w.isEmpty()) continue;
                    float s = 1f / (1f + rank / 70f);
                    Float old = out.get(w);
                    if (old == null || old < s) out.put(w, s);
                    set.add(w);
                    rank++;
                }
            }
        } catch (IOException ignored) {
        }
    }

    private void readBigrams(String name, HashMap<String, ArrayList<String>> out) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(ctx.getAssets().open(name), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                int i = line.indexOf(':');
                if (i <= 0) continue;
                String key = line.substring(0, i).trim();
                ArrayList<String> list = out.get(key);
                if (list == null) {
                    list = new ArrayList<>();
                    out.put(key, list);
                }
                for (String w : line.substring(i + 1).trim().split("\\s+")) if (!w.isEmpty() && !list.contains(w)) list.add(w);
            }
        } catch (IOException ignored) {
        }
    }

    private void readLearned(HashMap<String, Integer> u, HashMap<String, HashMap<String, Integer>> bb) {
        if (!file.exists()) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(file), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split("\t");
                try {
                    if (p.length == 3 && p[0].equals("u")) u.put(p[1], Integer.parseInt(p[2]));
                    else if (p.length == 4 && p[0].equals("b")) {
                        HashMap<String, Integer> m = bb.get(p[1]);
                        if (m == null) {
                            m = new HashMap<>();
                            bb.put(p[1], m);
                        }
                        m.put(p[2], Integer.parseInt(p[3]));
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
    }

    synchronized void learn(String prev, String word) {
        if (!ready) return;
        String w = norm(word);
        if (w.isEmpty() || w.length() > 24) return;
        for (int i = 0; i < w.length(); i++) if (Character.isDigit(w.charAt(i))) return;
        Integer c = uni.get(w);
        if (c == null && !base.containsKey(w)) {
            String[] n = new String[words.length + 1];
            System.arraycopy(words, 0, n, 0, words.length);
            n[words.length] = w;
            words = n;
        }
        uni.put(w, c == null ? 1 : c + 1);
        String p = prev == null || prev.isEmpty() ? "^" : norm(prev);
        HashMap<String, Integer> m = bi.get(p);
        if (m == null) {
            m = new HashMap<>();
            bi.put(p, m);
        }
        Integer bc = m.get(w);
        m.put(w, bc == null ? 1 : bc + 1);
        recent.add(w);
        if (recent.size() > 8) recent.remove(0);
        dirty = true;
    }

    synchronized void save() {
        if (!dirty || !ready) return;
        dirty = false;
        if (uni.size() > 6000) {
            ArrayList<String> drop = new ArrayList<>();
            for (Map.Entry<String, Integer> e : uni.entrySet()) if (e.getValue() <= 1) drop.add(e.getKey());
            for (String s : drop) uni.remove(s);
        }
        final StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : uni.entrySet()) sb.append("u\t").append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        int n = 0;
        for (Map.Entry<String, HashMap<String, Integer>> e : bi.entrySet()) {
            for (Map.Entry<String, Integer> f : e.getValue().entrySet()) {
                if (++n > 20000) break;
                sb.append("b\t").append(e.getKey()).append('\t').append(f.getKey()).append('\t').append(f.getValue()).append('\n');
            }
        }
        final String data = sb.toString();
        io.execute(() -> {
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(data.getBytes("UTF-8"));
            } catch (IOException ignored) {
            }
        });
    }

    synchronized void reset() {
        uni.clear();
        bi.clear();
        recent.clear();
        HashSet<String> all = new HashSet<>(base.keySet());
        words = all.toArray(new String[0]);
        dirty = false;
        file.delete();
    }

    private static String norm(String s) {
        return s.toLowerCase().replace('\u2019', '\'');
    }

    private int langBias() {
        int id = 0, en = 0;
        for (String w : recent) {
            boolean a = idSet.contains(w), b = enSet.contains(w);
            if (a && !b) id++;
            else if (b && !a) en++;
        }
        return id > en ? 1 : en > id ? -1 : 0;
    }

    private static String cap(String w) {
        return w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1);
    }

    private static String shape(String w, String cur, boolean capNext) {
        if (w.equals("i") || w.startsWith("i'")) return "I" + w.substring(1);
        if (cur.length() > 1 && cur.equals(cur.toUpperCase()) && !cur.equals(cur.toLowerCase())) return w.toUpperCase();
        if (cur.length() > 0 && Character.isUpperCase(cur.charAt(0))) return cap(w);
        if (cur.isEmpty() && capNext) return cap(w);
        return w;
    }

    private static final class Cand implements Comparable<Cand> {
        final String w;
        final float s;

        Cand(String w, float s) {
            this.w = w;
            this.s = s;
        }

        public int compareTo(Cand o) {
            return Float.compare(o.s, s);
        }
    }

    private static final String[] QWERTY = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
    private static final float[] QWERTY_SHIFT = {0f, 0.5f, 1.5f};

    private static boolean beside(char a, char b) {
        float ax = -9f, bx = -9f;
        int ay = -9, by = -9;
        for (int r = 0; r < 3; r++) {
            int i = QWERTY[r].indexOf(a), k = QWERTY[r].indexOf(b);
            if (i >= 0) {
                ax = i + QWERTY_SHIFT[r];
                ay = r;
            }
            if (k >= 0) {
                bx = k + QWERTY_SHIFT[r];
                by = r;
            }
        }
        return ay >= 0 && by >= 0 && Math.abs(ay - by) <= 1 && Math.abs(ax - bx) <= 1f;
    }

    private static boolean swapped(String a, String b) {
        if (a.length() != b.length()) return false;
        int i = 0;
        while (i < a.length() && a.charAt(i) == b.charAt(i)) i++;
        return i + 1 < a.length() && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i) && a.substring(i + 2).equals(b.substring(i + 2));
    }

    private static boolean slipped(String a, String b) {
        int n = a.length(), m = b.length();
        if (Math.abs(n - m) > 1) return false;
        int i = 0;
        while (i < n && i < m && a.charAt(i) == b.charAt(i)) i++;
        if (i == 0) return false;
        if (n == m) return i < n && beside(a.charAt(i), b.charAt(i)) && a.substring(i + 1).equals(b.substring(i + 1));
        if (n > m) return i < n && a.substring(i + 1).equals(b.substring(i));
        return i < m && a.substring(i).equals(b.substring(i + 1));
    }

    private String nearest(String typed, boolean wide) {
        String best = null;
        float top = 0f;
        for (String w : words) {
            if (Math.abs(w.length() - typed.length()) > 1 || w.equals(typed)) continue;
            Float b = base.get(w);
            Integer c = uni.get(w);
            if (b == null && (c == null || c < 3)) continue;
            boolean swap = swapped(typed, w);
            if (!swap && !(wide && typed.length() >= 4 && slipped(typed, w))) continue;
            float s = (b == null ? 0.05f : b) + (c == null ? 0f : 0.5f * (float) Math.log1p(c)) + (swap ? 1f : 0f);
            if (s > top) {
                top = s;
                best = w;
            }
        }
        return best;
    }

    synchronized String correct(String typed, int level) {
        if (!ready || level <= 0 || typed.length() < 3 || typed.length() > 20) return null;
        for (int i = 0; i < typed.length(); i++) {
            char c = typed.charAt(i);
            if (!Character.isLetter(c) || (i > 0 && Character.isUpperCase(c))) return null;
        }
        String n = norm(typed);
        Integer seen = uni.get(n);
        if (base.containsKey(n) || (seen != null && seen >= 2)) return null;
        if (n.charAt(n.length() - 1) == n.charAt(n.length() - 2)) return null;
        String best = nearest(n, level > 1);
        if (best == null) return null;
        return Character.isUpperCase(typed.charAt(0)) ? cap(best) : best;
    }

    synchronized ArrayList<String> suggest(String prevRaw, String curRaw, boolean capNext) {
        ArrayList<String> out = new ArrayList<>();
        if (!ready) return out;
        String cur = curRaw == null ? "" : curRaw.replace('\u2019', '\'');
        String p = norm(cur);
        String prev = prevRaw == null || prevRaw.isEmpty() ? "^" : norm(prevRaw);
        int bias = langBias();
        HashMap<String, Integer> ub = bi.get(prev);
        ArrayList<String> sb = seedBi.get(prev);
        ArrayList<Cand> list = new ArrayList<>();
        if (p.isEmpty()) {
            HashMap<String, Float> seen = new HashMap<>();
            if (ub != null) for (Map.Entry<String, Integer> e : ub.entrySet()) seen.put(e.getKey(), 1.2f + 0.7f * (float) Math.log1p(e.getValue()));
            if (sb != null) for (int i = 0; i < sb.size(); i++) {
                Float o = seen.get(sb.get(i));
                float v = 1.0f - 0.07f * i;
                seen.put(sb.get(i), o == null ? v : o + v * 0.5f);
            }
            for (Map.Entry<String, Float> e : seen.entrySet()) {
                if (!e.getKey().equals(prev)) list.add(new Cand(e.getKey(), e.getValue() + langBonus(e.getKey(), bias)));
            }
            if (list.size() < 8) {
                for (String w : words) {
                    Float b = base.get(w);
                    if (b == null || b < 0.55f || w.equals(prev) || seen.containsKey(w)) continue;
                    if (w.length() < 2 && !w.equals("i")) continue;
                    Integer uc = uni.get(w);
                    float s = b * 0.6f + (uc == null ? 0f : 0.15f * (float) Math.log1p(uc)) + langBonus(w, bias);
                    list.add(new Cand(w, s));
                }
            }
        } else {
            for (String w : words) {
                if (w.length() < p.length() || !w.startsWith(p)) continue;
                Float b = base.get(w);
                Integer uc = uni.get(w);
                if (b == null && uc != null && uc < 2 && p.length() < 2) continue;
                float s = (b == null ? 0.05f : b) + (uc == null ? 0f : Math.min(2.4f, 0.55f * (float) Math.log1p(uc)));
                if (ub != null) {
                    Integer bc = ub.get(w);
                    if (bc != null) s += 0.7f * (float) Math.log1p(bc) + 0.3f;
                }
                if (sb != null) {
                    int j = sb.indexOf(w);
                    if (j >= 0) s += 0.8f - 0.08f * j;
                }
                s += langBonus(w, bias);
                if (w.length() == p.length()) s -= 0.05f;
                list.add(new Cand(w, s));
            }
        }
        java.util.Collections.sort(list);
        if (p.length() >= 3 && list.size() < 3 && !base.containsKey(p)) {
            String near = nearest(p, true);
            if (near != null) list.add(0, new Cand(near, 0f));
        }
        for (Cand c : list) {
            String shaped = shape(c.w, cur, capNext);
            boolean dup = false;
            for (String o : out) if (o.equalsIgnoreCase(shaped)) dup = true;
            if (!dup) out.add(shaped);
            if (out.size() >= 5) break;
        }
        if (cur.length() >= 2) {
            boolean has = false;
            for (String o : out) if (o.equalsIgnoreCase(cur)) has = true;
            if (!has) {
                if (out.isEmpty()) out.add(cur);
                else out.add(1, cur);
                while (out.size() > 5) out.remove(out.size() - 1);
            }
        }
        return out;
    }

    private float langBonus(String w, int bias) {
        if (bias > 0 && idSet.contains(w)) return 0.18f;
        if (bias < 0 && enSet.contains(w)) return 0.18f;
        return 0f;
    }
}
