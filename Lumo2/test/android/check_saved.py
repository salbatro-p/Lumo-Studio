"""Independent LM-005/006 checks for the two StudioTest exports pulled after process exit."""
import argparse
import io
import json
from pathlib import Path
import subprocess
import wave
import zipfile

import numpy as np
from PIL import Image


def check_overlay(png):
    """Check straight-alpha import in another renderer without saving private frames."""
    with Image.open(io.BytesIO(png)) as image:
        original = np.asarray(image)
    for background, rgb in (("black", 0), ("white", 255)):
        output = subprocess.check_output([
            "ffmpeg", "-v", "error", "-threads", "1", "-filter_complex_threads", "1",
            "-f", "lavfi", "-i", f"color={background}:s=720x720:r=1,format=rgba",
            "-f", "image2pipe", "-i", "pipe:0", "-filter_complex",
            "[0:v][1:v]overlay=format=rgb,format=rgb24", "-frames:v", "1", "-f", "rawvideo", "-",
        ], input=png)
        composited = np.frombuffer(output, np.uint8).reshape(720, 720, 3)
        assert (composited[original[:, :, 3] == 0] == rgb).all()
        opaque = original[:, :, 3] == 255
        assert (composited[opaque] == original[opaque, :3]).all()


def check(folder, actor, rate, expected):
    count = rate // 2
    for kind in (1, 2):
        with zipfile.ZipFile(folder / f"{actor}-{kind}.zip") as bundle:
            assert bundle.testzip() is None
            with wave.open(io.BytesIO(bundle.read("voice.wav"))) as audio:
                assert (audio.getsampwidth(), audio.getframerate(), audio.getnchannels()) == (2, 44100, 1)
                assert audio.readframes(audio.getnframes()) == expected
            plan = json.loads(bundle.read("motion.json"))
            assert plan["fps"] == rate and plan["character"].lower() == actor.lower()
            assert plan["cues"] == [
                {"action": "wave", "at": 0, "duration": 490, "strength": 1},
                {"mouth": "MBP", "at": 70, "duration": 90, "strength": 1},
            ]
            if kind == 1:
                assert bundle.read(actor + ".glb") == (folder / f"{actor}-0.glb").read_bytes()
                continue
            assert (plan["frames"], plan["width"], plan["height"]) == (count, 720, 720)
            margins = []
            for i in range(count):
                with Image.open(io.BytesIO(bundle.read(f"frames/{i:05d}.png"))) as image:
                    assert image.size == (720, 720) and image.mode == "RGBA"
                    alpha = image.getchannel("A")
                    assert alpha.getextrema() == (0, 255)
                    left, top, right, bottom = alpha.getbbox()
                    margins.append(min(left, top, 720 - right, 720 - bottom))
            assert min(margins) >= 36
            check_overlay(bundle.read("frames/00000.png"))
    print(f"{actor} GLB matches ZIP, both motion plans and WAVs match, "
          f"{count} RGBA frames, minimum clear border {min(margins)}/720 px, black/white overlays OK")
    video = str(folder / f"{actor}-3.mp4")
    media = json.loads(subprocess.check_output([
        "ffprobe", "-v", "error", "-count_frames", "-show_streams", "-of", "json", video,
    ]))
    tracks = {track["codec_name"]: track for track in media["streams"]}
    assert len(media["streams"]) == 2
    picture, audio = tracks["h264"], tracks["aac"]
    assert (picture["width"], picture["height"], int(picture["nb_read_frames"])) == (720, 720, count)
    assert int(audio["sample_rate"]) == 44100 and audio["channels"] == 1
    for track in (audio, picture):
        assert abs(float(track["duration"]) - .5) <= .024 and float(track["start_time"]) == 0
    pcm = subprocess.check_output(["ffmpeg", "-v", "error", "-i", video, "-vn", "-f", "s16le", "-"])
    reference = np.frombuffer(expected, "<i2")
    decoded = np.frombuffer(pcm, "<i2")[:len(reference)]
    correlation = np.corrcoef(reference, decoded)[0, 1]
    assert correlation > .95
    print(f"{actor} AVC {count} frames / {picture['duration']} s, "
          f"AAC {audio['duration']} s, zero-lag PCM correlation {correlation:.4f}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("evidence", type=Path)
    args = parser.parse_args()
    source = (Path(__file__).resolve().parents[2] / "assets/burak.pcm").read_bytes()
    for name, fps in (("LUMO", 30), ("Snow", 24)):
        check(args.evidence, name, fps, source[44100:88200])
