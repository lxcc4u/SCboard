package com.scboard;

import android.app.Activity;
import android.content.res.AssetFileDescriptor;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.ViewGroup;
import android.widget.FrameLayout;

final class Intro {
    static void play(Activity a, Runnable done) {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        FrameLayout cover = new FrameLayout(a);
        cover.setBackgroundColor(0xFF000000);
        cover.setClickable(true);
        cover.setTranslationZ(Ui.dp(a, 100));
        TextureView screen = new TextureView(a);
        int wide = a.getResources().getDisplayMetrics().widthPixels;
        cover.addView(screen, new FrameLayout.LayoutParams(wide, wide * 16 / 9, Gravity.CENTER));
        MediaPlayer player = new MediaPlayer();
        boolean[] over = {false};
        Runnable end = () -> {
            if (over[0]) return;
            over[0] = true;
            done.run();
            try {
                if (player.isPlaying()) player.pause();
            } catch (IllegalStateException ignored) {
            }
            Fade.leave(cover, () -> {
                decor.removeView(cover);
                player.release();
            });
        };
        screen.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            public void onSurfaceTextureAvailable(SurfaceTexture texture, int w, int h) {
                if (over[0]) return;
                try (AssetFileDescriptor file = a.getAssets().openFd("intro.mp4")) {
                    player.setDataSource(file.getFileDescriptor(), file.getStartOffset(), file.getLength());
                    player.setSurface(new Surface(texture));
                    player.setOnPreparedListener(p -> {
                        if (!over[0]) p.start();
                    });
                    player.setOnCompletionListener(p -> end.run());
                    player.setOnErrorListener((p, what, extra) -> {
                        end.run();
                        return true;
                    });
                    player.prepareAsync();
                } catch (java.io.IOException | RuntimeException e) {
                    end.run();
                }
            }

            public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int w, int h) {
            }

            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                end.run();
                return true;
            }

            public void onSurfaceTextureUpdated(SurfaceTexture texture) {
            }
        });
        decor.addView(cover, new ViewGroup.LayoutParams(-1, -1));
        cover.postDelayed(end, 3500);
    }
}
