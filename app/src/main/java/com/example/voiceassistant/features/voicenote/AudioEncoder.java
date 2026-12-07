package com.example.voiceassistant.features.voicenote;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/**
 * Turns the speech engine's 16-bit PCM .wav into a small AAC .m4a (what chat apps play inline),
 * on the device with MediaCodec. Returns null on any problem so the caller can share the .wav.
 * Background thread only.
 */
public final class AudioEncoder {
    private AudioEncoder() {}

    private static final String TAG = "AudioEncoder";
    private static final String MIME = MediaFormat.MIMETYPE_AUDIO_AAC;
    private static final int BIT_RATE = 64_000;
    private static final long TIMEOUT_US = 10_000;

    /** The .m4a next to {@code wav}, or null (then nothing is left behind). */
    public static File toM4a(File wav) {
        File out = new File(wav.getParentFile(), wav.getName().replaceAll("\\.wav$", "") + ".m4a");
        MediaCodec codec = null;
        MediaMuxer muxer = null;
        boolean muxerStarted = false;
        try (InputStream in = new FileInputStream(wav)) {
            byte[] head = new byte[4096];
            int headLength = readFully(in, head);
            WavInfo info = WavInfo.parse(head, headLength, wav.length());
            if (info == null || info.bitsPerSample != 16 || info.channels > 2) return null;

            MediaFormat format = MediaFormat.createAudioFormat(MIME, info.sampleRate, info.channels);
            format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            format.setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE);
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384);
            codec = MediaCodec.createEncoderByType(MIME);
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            muxer = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

            // The samples: what is left of the header buffer, then the rest of the file.
            PcmReader pcm = new PcmReader(head, info.dataOffset, headLength, in, info.dataLength);
            int frameBytes = info.channels * 2;
            long bytesFed = 0;
            boolean inputDone = false;
            int track = -1;
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            long deadline = System.currentTimeMillis() + 60_000;
            while (true) {
                if (System.currentTimeMillis() > deadline) return fail(out);
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(TIMEOUT_US);
                    if (inIndex >= 0) {
                        ByteBuffer buf = codec.getInputBuffer(inIndex);
                        int room = buf == null ? 0 : (buf.capacity() / frameBytes) * frameBytes;
                        byte[] chunk = new byte[Math.min(room, 8192)];
                        int n = pcm.read(chunk);
                        long ptsUs = bytesFed * 1_000_000L / info.bytesPerSecond();
                        if (n <= 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            buf.clear();
                            buf.put(chunk, 0, n);
                            codec.queueInputBuffer(inIndex, 0, n, ptsUs, 0);
                            bytesFed += n;
                        }
                    }
                }
                int outIndex = codec.dequeueOutputBuffer(bi, TIMEOUT_US);
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.getOutputFormat());
                    muxer.start();
                    muxerStarted = true;
                } else if (outIndex >= 0) {
                    ByteBuffer data = codec.getOutputBuffer(outIndex);
                    boolean config = (bi.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                    if (data != null && bi.size > 0 && !config && muxerStarted) {
                        data.position(bi.offset);
                        data.limit(bi.offset + bi.size);
                        muxer.writeSampleData(track, data, bi);
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                    if ((bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                }
            }
            return muxerStarted && out.length() > 0 ? out : fail(out);
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "AAC encoding failed, sharing the wav: " + e.getMessage());
            return fail(out);
        } finally {
            if (codec != null) {
                try {
                    codec.stop();
                } catch (RuntimeException ignored) {
                    // never started
                }
                codec.release();
            }
            if (muxer != null) {
                try {
                    if (muxerStarted) muxer.stop();
                } catch (RuntimeException ignored) {
                    // no samples written
                }
                muxer.release();
            }
        }
    }

    private static File fail(File out) {
        //noinspection ResultOfMethodCallIgnored
        out.delete();
        return null;
    }

    private static int readFully(InputStream in, byte[] buf) throws IOException {
        int total = 0;
        while (total < buf.length) {
            int n = in.read(buf, total, buf.length - total);
            if (n < 0) break;
            total += n;
        }
        return total;
    }

    /** The sample bytes: first from the header buffer, then the stream, never past the data chunk. */
    static final class PcmReader {
        private final byte[] head;
        private int headPos;
        private final int headEnd;
        private final InputStream in;
        private long left;

        PcmReader(byte[] head, int from, int headEnd, InputStream in, long length) {
            this.head = head;
            this.headPos = from;
            this.headEnd = headEnd;
            this.in = in;
            this.left = length;
        }

        int read(byte[] out) throws IOException {
            if (left <= 0 || out.length == 0) return 0;
            int want = (int) Math.min(out.length, left);
            int n = 0;
            if (headPos < headEnd) {
                n = Math.min(want, headEnd - headPos);
                System.arraycopy(head, headPos, out, 0, n);
                headPos += n;
            }
            while (n < want) {
                int r = in.read(out, n, want - n);
                if (r < 0) break;
                n += r;
            }
            n -= n % 2; // whole 16-bit samples
            left -= n;
            return n;
        }
    }
}
