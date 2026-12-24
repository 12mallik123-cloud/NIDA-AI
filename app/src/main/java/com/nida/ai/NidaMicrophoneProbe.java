package com.nida.ai;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.AudioManager;

/** Short direct AudioRecord check, independent of Android's speech-recognition provider. */
public final class NidaMicrophoneProbe {
    private static final int SAMPLE_RATE = 16000;

    private NidaMicrophoneProbe() { }

    public static String captureTest(Context context) {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            return "NIDA_MIC_PERMISSION_MISSING: Grant NIDA microphone permission. "
                    + "'Allow only while using the app' is the correct option.";
        }

        AudioManager audioManager =
                (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager != null && audioManager.isMicrophoneMute()) {
            return "DEVICE_MICROPHONE_MUTED: Turn on the phone's Microphone access quick setting.";
        }

        int minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);

        if (minBuffer <= 0) {
            return "AUDIO_INPUT_UNAVAILABLE: Android returned an invalid microphone buffer size.";
        }

        AudioRecord record = null;
        try {
            int bufferBytes = Math.max(minBuffer, SAMPLE_RATE);
            record = new AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes);

            if (record.getState() != AudioRecord.STATE_INITIALIZED) {
                return "AUDIO_INPUT_INIT_FAILED: Android could not initialize the microphone.";
            }

            record.startRecording();
            if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                return "AUDIO_INPUT_START_FAILED: Android did not start microphone capture.";
            }

            short[] samples = new short[1024];
            int read = record.read(samples, 0, samples.length);
            if (read <= 0) {
                return "AUDIO_INPUT_READ_FAILED: AudioRecord returned " + read + ".";
            }

            long energy = 0;
            for (int i = 0; i < read; i++) energy += Math.abs((int) samples[i]);
            long average = energy / read;

            return "NIDA_MIC_OK: Direct microphone capture succeeded (" + read
                    + " samples, average level " + average + ").";
        } catch (SecurityException error) {
            return "AUDIO_PERMISSION_BLOCKED: Android denied direct microphone capture. "
                    + "Keep NIDA open when enabling the assistant and check the device microphone switch.";
        } catch (IllegalStateException error) {
            return "AUDIO_INPUT_STATE_ERROR: " + error.getMessage();
        } catch (Exception error) {
            return "AUDIO_INPUT_ERROR: " + error.getClass().getSimpleName()
                    + " — " + error.getMessage();
        } finally {
            if (record != null) {
                try {
                    if (record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                        record.stop();
                    }
                } catch (Exception ignored) { }
                try { record.release(); } catch (Exception ignored) { }
            }
        }
    }
}
