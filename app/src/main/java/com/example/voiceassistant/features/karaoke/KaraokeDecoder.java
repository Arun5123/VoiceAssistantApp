package com.example.voiceassistant.features.karaoke;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.util.Log;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.function.BooleanSupplier;

/** Decodes a song (any format the phone supports) to 16-bit PCM with MediaExtractor + MediaCodec. Worker thread only. */
public final class KaraokeDecoder {
    private static final String TAG = "KaraokeDecoder";

    private KaraokeDecoder() {
    }

    public interface Sink {
        /** Called first, and again if the codec changes its output format. */
        void onFormat(int sampleRate, int channels);

        /** Interleaved samples; the array is reused, copy what you keep. */
        void onPcm(short[] samples, int count);
    }

    /** Reads format only: {sampleRate, channels}, or null. */
    public static int[] probe(Context ctx, String uri) {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(ctx, Uri.parse(uri), null);
            int t = audioTrack(ex);
            if (t < 0) return null;
            MediaFormat f = ex.getTrackFormat(t);
            return new int[] {f.getInteger(MediaFormat.KEY_SAMPLE_RATE), f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)};
        } catch (RuntimeException | java.io.IOException e) {
            Log.w(TAG, "probe failed: " + e.getMessage());
            return null;
        } finally {
            ex.release();
        }
    }

    private static int audioTrack(MediaExtractor ex) {
        for (int i = 0; i < ex.getTrackCount(); i++) {
            String mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) return i;
        }
        return -1;
    }

    /** Decodes the whole song into the sink. False on failure or when {@code cancelled} turned true. */
    public static boolean decode(Context ctx, String uri, Sink sink, BooleanSupplier cancelled) {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        try {
            ex.setDataSource(ctx, Uri.parse(uri), null);
            int t = audioTrack(ex);
            if (t < 0) return false;
            ex.selectTrack(t);
            MediaFormat f = ex.getTrackFormat(t);
            codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
            codec.configure(f, null, null, 0);
            codec.start();
            sink.onFormat(f.getInteger(MediaFormat.KEY_SAMPLE_RATE), f.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inDone = false;
            short[] tmp = new short[0];
            while (true) {
                if (cancelled.getAsBoolean()) return false;
                if (!inDone) {
                    int i = codec.dequeueInputBuffer(10_000);
                    if (i >= 0) {
                        ByteBuffer b = codec.getInputBuffer(i);
                        int n = b == null ? -1 : ex.readSampleData(b, 0);
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            codec.queueInputBuffer(i, 0, n, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                }
                int o = codec.dequeueOutputBuffer(info, 10_000);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat nf = codec.getOutputFormat();
                    sink.onFormat(nf.getInteger(MediaFormat.KEY_SAMPLE_RATE), nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
                } else if (o >= 0) {
                    ByteBuffer ob = codec.getOutputBuffer(o);
                    if (ob != null && info.size > 0) {
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        ShortBuffer sb = ob.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                        int n = sb.remaining();
                        if (tmp.length < n) tmp = new short[n];
                        sb.get(tmp, 0, n);
                        sink.onPcm(tmp, n);
                    }
                    codec.releaseOutputBuffer(o, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return true;
                }
            }
        } catch (RuntimeException | java.io.IOException e) {
            Log.w(TAG, "decode failed: " + e.getMessage());
            return false;
        } finally {
            if (codec != null) {
                try {
                    codec.stop();
                } catch (RuntimeException ignored) {
                    // already stopped
                }
                codec.release();
            }
            ex.release();
        }
    }
}
