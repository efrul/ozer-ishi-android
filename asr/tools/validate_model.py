#!/usr/bin/env python3
"""בדיקת תקינות ב-CI: מודל ההכתבה מול sherpa-onnx (אותו C++ של האפליקציה, דרך pip), באותן הגדרות ואותו כלל סוף דיבור
כמו ב-Engine.java. מדפיס תמלול, ומתי ההקשבה הייתה נעצרת. נכשל אם פחות ממחצית ההקלטות מזוהות.

שימוש: validate_model.py <תיקיית מודל> <תיקיית wav (שם הקובץ = המילים שנאמרו)>
"""
import sys, wave, pathlib, difflib, re
import numpy as np
import sherpa_onnx

SR = 16000
END_MS = 1500          # כמו ברירת המחדל של השירות
SEGMENT_SILENCE = 0.6  # כמו SEGMENT_SILENCE ב-Engine.java


def norm(s):
    return re.sub(r"[^א-ת ]", "", s).strip()


def read_wav(p):
    with wave.open(str(p)) as w:
        assert w.getframerate() == SR and w.getnchannels() == 1 and w.getsampwidth() == 2, p
        return np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(np.float32) / 32768.0


def text_of(rec, s):
    r = rec.get_result(s)
    return (r if isinstance(r, str) else r.text).strip()


def check_vad(model, wavs):
    """Silero: מזהה דיבור בהקלטות ושקט בשקט. נכשל רק אם המודל לא נטען או לא מזהה כלום."""
    try:
        cfg = sherpa_onnx.VadModelConfig(
            silero_vad=sherpa_onnx.SileroVadModelConfig(
                model=str(model / "silero_vad.onnx"), threshold=0.4, min_silence_duration=0.3,
                min_speech_duration=0.1, window_size=512),
            sample_rate=SR, num_threads=1)
        vad = sherpa_onnx.VoiceActivityDetector(cfg, buffer_size_in_seconds=30)
    except Exception as e:  # noqa: BLE001
        print("VAD לא נטען:", e)
        return False
    heard = 0
    for w in wavs:
        pcm = read_wav(w)
        vad.reset()
        seen = False
        for i in range(0, len(pcm) - 511, 512):
            vad.accept_waveform(pcm[i:i + 512])
            seen = seen or vad.is_speech_detected()
        heard += seen
    vad.reset()
    for i in range(0, 4 * SR, 512):
        vad.accept_waveform(np.zeros(512, dtype=np.float32))
    quiet = not vad.is_speech_detected()
    print(f"VAD heard speech in {heard} of {len(wavs)} clips; silence reads as quiet: {quiet}")
    return heard > 0 and quiet


def main():
    model = pathlib.Path(sys.argv[1])
    audio = pathlib.Path(sys.argv[2])
    print("sherpa_onnx", getattr(sherpa_onnx, "__version__", "?"))
    rec = sherpa_onnx.OnlineRecognizer.from_transducer(
        tokens=str(model / "tokens.txt"),
        encoder=str(model / "encoder.int8.onnx"),
        decoder=str(model / "decoder.int8.onnx"),
        joiner=str(model / "joiner.int8.onnx"),
        num_threads=2,
        sample_rate=SR,
        feature_dim=80,
        enable_endpoint_detection=True,
        rule1_min_trailing_silence=60.0,
        rule2_min_trailing_silence=SEGMENT_SILENCE,
        rule3_min_utterance_length=20.0,
        decoding_method="greedy_search",
        provider="cpu",
    )
    wavs = sorted(audio.glob("*.wav"))
    if not wavs:
        print("אין הקלטות לבדיקה")
        return 0
    vad_ok = check_vad(model, wavs)
    good = 0
    for w in wavs:
        pcm = read_wav(w)
        # הקלטה + 4 שניות שקט, בחלקים של 0.1 שנייה, כמו הקלטה חיה
        sig = np.concatenate([pcm, np.zeros(4 * SR, dtype=np.float32)])
        s = rec.create_stream()
        done, shown, last_change, stopped_at = [], "", 0, None
        pos = 0
        while pos < len(sig):
            chunk = sig[pos:pos + 1600]
            pos += len(chunk)
            s.accept_waveform(SR, chunk)
            while rec.is_ready(s):
                rec.decode_stream(s)
            cur = text_of(rec, s)
            if rec.is_endpoint(s):
                if cur:
                    done.append(cur)
                rec.reset(s)
                cur = ""
            now = " ".join(done + ([cur] if cur else []))
            if now != shown:
                shown, last_change = now, pos
            if stopped_at is None and shown and (pos - last_change) >= END_MS * SR // 1000:
                stopped_at = pos
                break
        s.input_finished()
        while rec.is_ready(s):
            rec.decode_stream(s)
        cur = text_of(rec, s)
        if cur:
            done.append(cur)
        text = " ".join(done)
        expected = w.stem
        sim = difflib.SequenceMatcher(None, norm(text), norm(expected)).ratio()
        ok = sim >= 0.6
        good += ok
        after = (stopped_at - len(pcm)) * 1000 // SR if stopped_at else None
        print(f"{'OK ' if ok else 'BAD'} sim={sim:.2f} expected='{expected}' got='{text}' "
              f"listening_stops_{after}ms_after_audio_ends")
    print(f"recognized {good} of {len(wavs)}")
    if not vad_ok:
        print("Silero VAD לא עבר את הבדיקה")
        return 1
    return 0 if good * 2 >= len(wavs) else 1


if __name__ == "__main__":
    sys.exit(main())
