/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.playback;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.AudioDeviceInfo;
import android.net.Uri;
import android.os.Handler;
import android.view.Surface;
import android.view.TextureView;

import androidx.annotation.OptIn;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.MediaClock;
import androidx.media3.exoplayer.Renderer;
import androidx.media3.exoplayer.RenderersFactory;
import androidx.media3.exoplayer.SeekParameters;
import androidx.media3.exoplayer.audio.AudioRendererEventListener;
import androidx.media3.exoplayer.audio.DefaultAudioSink;
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer;

import com.kooo.evcam.AppLog;

import java.io.File;

@OptIn(markerClass = UnstableApi.class)
public class ManagedVideoPlayer {

    private static final String TAG = "ManagedVideoPlayer";

    private static final int BUFFER_MIN_MS = 2000;
    private static final int BUFFER_MAX_MS = 4000;
    private static final int BUFFER_TO_START_MS = 500;
    private static final int BUFFER_TO_RESUME_MS = 1000;

    public interface Listener {
        void onPrepared(ManagedVideoPlayer player, int durationMs);

        void onCompletion(ManagedVideoPlayer player);

        void onError(ManagedVideoPlayer player, int what, int extra);

        void onFirstFrame(ManagedVideoPlayer player);
    }

    public interface SurfaceRoute {
        Surface open(SurfaceTexture display, int width, int height);

        void close();
    }

    public static class SimpleListener implements Listener {
        @Override public void onPrepared(ManagedVideoPlayer player, int durationMs) { }
        @Override public void onCompletion(ManagedVideoPlayer player) { }
        @Override public void onError(ManagedVideoPlayer player, int what, int extra) { }
        @Override public void onFirstFrame(ManagedVideoPlayer player) { }
    }

    private static final AudioAttributes PLAYER_SOUND = new AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build();

    public static final android.media.AudioAttributes SOUND_ATTRIBUTES =
            PLAYER_SOUND.getAudioAttributesV21().audioAttributes;

    private final TextureView textureView;
    private boolean audible;
    private PlaybackAudioFocus soundFocus;
    private boolean fileHasSound;

    private ExoPlayer player;
    private Surface surface;
    private SurfaceRoute route;
    private Listener listener = new SimpleListener();

    private boolean surfaceReady;
    private boolean prepared;
    private boolean shown;
    private boolean released;
    private boolean playWhenReady;
    private int generation;

    private long startOffsetMs;
    private boolean startExact;

    private String pendingPath;
    private long pendingOffsetMs;
    private boolean pendingExact;

    private String currentPath;

    public void setAudible(boolean audible) {
        this.audible = audible;
    }

    public void setSoundFocus(PlaybackAudioFocus focus) {
        this.soundFocus = focus;
    }

    public ManagedVideoPlayer(TextureView textureView) {
        this.textureView = textureView;
        textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                surface = route != null ? route.open(st, w, h) : null;
                if (surface == null) {
                    surface = new Surface(st);
                }
                surfaceReady = true;
                if (player != null) {
                    player.setVideoSurface(surface);
                } else if (pendingPath != null) {
                    String path = pendingPath;
                    long offset = pendingOffsetMs;
                    pendingPath = null;
                    open(path, offset, playWhenReady, pendingExact);
                }
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                surfaceReady = false;
                releasePlayer();
                if (surface != null) {
                    surface.release();
                    surface = null;
                }
                if (route != null) {
                    route.close();
                }
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture st) {
            }
        });
    }

    public void setSurfaceRoute(SurfaceRoute route) {
        this.route = route;
    }

    public void setListener(Listener listener) {
        this.listener = listener != null ? listener : new SimpleListener();
    }

    public TextureView getView() {
        return textureView;
    }

    public String getCurrentPath() {
        return currentPath;
    }

    public boolean isPrepared() {
        return prepared && player != null;
    }

    public void open(String path, long offsetMs, boolean autoPlay) {
        open(path, offsetMs, autoPlay, false);
    }

    public void open(String path, long offsetMs, boolean autoPlay, boolean exact) {
        if (released || path == null) {
            return;
        }
        playWhenReady = autoPlay;

        if (!surfaceReady) {
            pendingPath = path;
            pendingOffsetMs = offsetMs;
            pendingExact = exact;
            return;
        }

        releasePlayer();

        final int myGeneration = ++generation;
        currentPath = path;
        prepared = false;
        shown = false;
        fileHasSound = false;
        startOffsetMs = offsetMs;
        startExact = exact;

        try {
            Context context = textureView.getContext();
            ExoPlayer exo = new ExoPlayer.Builder(context, renderers(context.getApplicationContext()))
                    .setLoadControl(new DefaultLoadControl.Builder()
                            .setBufferDurationsMs(BUFFER_MIN_MS, BUFFER_MAX_MS, BUFFER_TO_START_MS, BUFFER_TO_RESUME_MS)
                            .build())
                    .build();
            player = exo;
            exo.setVideoSurface(surface);
            if (audible) {
                exo.setAudioAttributes(PLAYER_SOUND, false);
                AudioDeviceInfo speaker = com.kooo.evcam.sound.CarSpeakers.cabin(context);
                if (speaker != null) {
                    exo.setPreferredAudioDevice(speaker);
                }
            }

            exo.addListener(new Player.Listener() {
                @Override
                public void onPlaybackStateChanged(int state) {
                    if (myGeneration != generation) {
                        return;
                    }
                    if (state == Player.STATE_READY || state == Player.STATE_ENDED) {
                        settled(myGeneration);
                    }
                    if (state == Player.STATE_ENDED && myGeneration == generation) {
                        listener.onCompletion(ManagedVideoPlayer.this);
                    }
                }

                @Override
                public void onPlayerError(PlaybackException error) {
                    if (myGeneration != generation) {
                        return;
                    }
                    AppLog.w(TAG, "播放出错 " + error.getErrorCodeName() + " path=" + path + "：" + error);
                    prepared = false;
                    listener.onError(ManagedVideoPlayer.this, error.errorCode, 0);
                }
            });

            exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(new File(path))));
            exo.prepare();
        } catch (Exception e) {
            AppLog.e(TAG, "打开失败: " + path, e);
            prepared = false;
            releasePlayer();
            listener.onError(this, -1, 0);
        }
    }

    private void settled(int myGeneration) {
        if (!prepared) {
            prepared = true;
            fileHasSound = audible && player.getCurrentTracks().isTypeSelected(C.TRACK_TYPE_AUDIO);
            boolean moving = startOffsetMs > 0;
            if (moving) {
                if (startExact) {
                    seekToExact(startOffsetMs);
                } else {
                    seekTo(startOffsetMs);
                }
            }
            if (playWhenReady) {
                claimSoundFocus();
                player.play();
            }
            listener.onPrepared(this, getDuration());
            if (moving || myGeneration != generation) {
                return;
            }
        } else if (shown) {
            return;
        }
        shown = true;
        listener.onFirstFrame(this);
    }

    public void seekTo(long positionMs) {
        seek(positionMs, SeekParameters.CLOSEST_SYNC);
    }

    public void seekToExact(long positionMs) {
        seek(positionMs, SeekParameters.EXACT);
    }

    private void seek(long positionMs, SeekParameters how) {
        if (!isPrepared()) {
            return;
        }
        player.setSeekParameters(how);
        player.seekTo(positionMs);
    }

    public void play() {
        playWhenReady = true;
        if (isPrepared() && !player.getPlayWhenReady()) {
            claimSoundFocus();
            player.play();
        }
    }

    private void claimSoundFocus() {
        if (fileHasSound && soundFocus != null) {
            soundFocus.request();
        }
    }

    public void pause() {
        playWhenReady = false;
        if (isPrepared()) {
            player.pause();
        }
    }

    public boolean isPlaying() {
        return isPrepared() && player.getPlayWhenReady()
                && player.getPlaybackState() != Player.STATE_ENDED;
    }

    public int getCurrentPosition() {
        return isPrepared() ? (int) player.getCurrentPosition() : 0;
    }

    public int getVideoWidth() {
        return isPrepared() ? player.getVideoSize().width : 0;
    }

    public int getVideoHeight() {
        return isPrepared() ? player.getVideoSize().height : 0;
    }

    public int getDuration() {
        return isPrepared() ? (int) Math.max(0L, player.getDuration()) : 0;
    }

    public void setSpeed(float speed) {
        if (!isPrepared() || speed <= 0f) {
            return;
        }
        player.setPlaybackParameters(new PlaybackParameters(speed));
    }

    public void stop() {
        releasePlayer();
        currentPath = null;
        pendingPath = null;
    }

    public void release() {
        released = true;
        releasePlayer();
        if (surface != null) {
            surface.release();
            surface = null;
        }
        if (route != null) {
            route.close();
        }
    }

    private void releasePlayer() {
        generation++;
        prepared = false;
        ExoPlayer exo = player;
        player = null;
        if (exo != null) {
            exo.release();
        }
    }

    private RenderersFactory renderers(Context context) {
        boolean withSound = audible;
        return (eventHandler, videoListener, audioListener, textOutput, metadataOutput) -> {
            Renderer video = new MediaCodecVideoRenderer.Builder(context)
                    .setEventHandler(eventHandler)
                    .setEventListener(videoListener)
                    .build();
            if (!withSound) {
                return new Renderer[]{video};
            }
            return new Renderer[]{video, new FollowingAudioRenderer(context, eventHandler, audioListener)};
        };
    }

    private static final class FollowingAudioRenderer extends MediaCodecAudioRenderer {

        private long positionUs;

        FollowingAudioRenderer(Context context, Handler eventHandler, AudioRendererEventListener eventListener) {
            super(context, MediaCodecSelector.DEFAULT, eventHandler, eventListener,
                    new DefaultAudioSink.Builder(context).build());
        }

        @Override
        public MediaClock getMediaClock() {
            return null;
        }

        @Override
        public void render(long positionUs, long elapsedRealtimeUs) throws ExoPlaybackException {
            this.positionUs = positionUs;
            super.render(positionUs, elapsedRealtimeUs);
        }

        @Override
        public boolean isEnded() {
            long last = getLastBufferInStreamPresentationTimeUs();
            return super.isEnded() || (last != C.TIME_UNSET && positionUs >= last);
        }

        @Override
        public void setPlaybackSpeed(float currentPlaybackSpeed, float targetPlaybackSpeed)
                throws ExoPlaybackException {
            super.setPlaybackSpeed(currentPlaybackSpeed, targetPlaybackSpeed);
            setPlaybackParameters(new PlaybackParameters(targetPlaybackSpeed));
        }
    }
}
