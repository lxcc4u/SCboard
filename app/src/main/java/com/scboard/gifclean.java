package com.scboard;

import java.io.ByteArrayOutputStream;

final class GifClean {
    private static final int SIDE = 4096, FRAMES = 3000;
    private static final long PIXELS = 1_500_000_000L;

    private final byte[] in;
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private int at, good, frames, wide, tall;
    private boolean timed;

    private GifClean(byte[] in) {
        this.in = in;
    }

    static byte[] clean(byte[] data) {
        GifClean g = new GifClean(data);
        try {
            g.run();
        } catch (IndexOutOfBoundsException ignored) {
        }
        return g.result();
    }

    private byte[] result() {
        if (good == 0) return null;
        byte[] safe = java.util.Arrays.copyOf(out.toByteArray(), good + 1);
        safe[good] = 0x3B;
        safe[6] = (byte) wide;
        safe[7] = (byte) (wide >> 8);
        safe[8] = (byte) tall;
        safe[9] = (byte) (tall >> 8);
        return safe;
    }

    private int next() {
        return in[at++] & 255;
    }

    private void copy(int n) {
        out.write(in, at, n);
        at += n;
    }

    private void blocks(boolean keep) {
        while (true) {
            int n = in[at] & 255;
            if (keep) out.write(in, at, n + 1);
            else if (at + n >= in.length) throw new IndexOutOfBoundsException();
            at += n + 1;
            if (n == 0) return;
        }
    }

    private int word(int i) {
        return (in[i] & 255) | (in[i + 1] & 255) << 8;
    }

    private void control(int flags, int delay, int clear) {
        byte[] block = {0x21, (byte) 0xF9, 4, (byte) flags, (byte) delay, (byte) (delay >> 8), (byte) clear, 0};
        out.write(block, 0, block.length);
    }

    private void run() {
        String head = new String(in, 0, 6);
        if (!head.equals("GIF89a") && !head.equals("GIF87a")) return;
        int w = word(6), h = word(8), packed = in[10] & 255;
        if (w < 1 || h < 1 || w > SIDE || h > SIDE) return;
        wide = w;
        tall = h;
        copy(13);
        if ((packed & 128) != 0) copy(3 << ((packed & 7) + 1));
        while (true) {
            int kind = next();
            if (kind == 0x3B) return;
            if (kind == 0) continue;
            if (kind == 0x2C) {
                int left = word(at), top = word(at + 2), fw = word(at + 4), fh = word(at + 6), flags = in[at + 8] & 255;
                if (fw < 1 || fh < 1 || left + fw > SIDE || top + fh > SIDE) return;
                wide = Math.max(wide, left + fw);
                tall = Math.max(tall, top + fh);
                if (++frames > FRAMES || (long) wide * tall * frames > PIXELS) return;
                if (!timed) control(0, 10, 0);
                timed = false;
                out.write(kind);
                copy(9);
                if ((flags & 128) != 0) copy(3 << ((flags & 7) + 1));
                int code = in[at] & 255;
                if (code < 2 || code > 8) return;
                copy(1);
                blocks(true);
                good = out.size();
            } else if (kind == 0x21) {
                int label = next();
                if (label == 0xF9 && (in[at] & 255) == 4 && in[at + 5] == 0) {
                    int delay = word(at + 2);
                    control(in[at + 1] & 255, delay < 2 ? 10 : delay, in[at + 4] & 255);
                    timed = true;
                    at += 6;
                    continue;
                }
                boolean loop = label == 0xFF && (in[at] & 255) == 11 && new String(in, at + 1, 11).equals("NETSCAPE2.0");
                boolean keep = loop;
                if (keep) {
                    out.write(kind);
                    out.write(label);
                }
                blocks(keep);
            } else return;
        }
    }
}
