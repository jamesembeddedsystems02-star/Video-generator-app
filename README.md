# Knowledge Universe Offline Video Studio for Android

Native Android offline narrated video and subtitle creator: local text-to-speech integration, image-based scenes, WAV, SRT and H.264/AAC MP4 export. No cloud API required.

Version 0.2 preview. Native Android client with no INTERNET permission, no Colab, no server and no paid API.

## Initial setup (download once)
- Install the official [Sherpa-ONNX Kokoro TTS engine APK](https://k2-fsa.github.io/sherpa/onnx/tts/apk-engine.html) matching your phone architecture. Open it and configure the model. The studio connects through Android TextToSpeech and rejects voices that report a network requirement. Exact voice availability depends on the installed engine. No voice model is bundled in this APK.
- Optional: install [Local Dream](https://github.com/xororz/local-dream/releases) and a compatible Stable Diffusion model. Generate images on your phone, save them, then import into the studio. Local Dream is a separate app, not an embedded inference engine.

## Workflow
1. Connect Sherpa and select an offline voice.
2. Enter a title and one narration sentence per line.
3. Import images or generate a title-card PNG.
4. Generate WAV or a narrated 720p (15 fps) / 1080p (30 fps) H.264/AAC MP4. The native renderer uses actual measured PCM durations for subtitles and scene timing.
5. Save MP4, WAV, PNG and SRT using Android's document picker.

The video renderer creates narrated slides with a moving timeline marker; it does not generate photorealistic video from a prompt. Device codecs, speed, thermal behavior and actual neural synthesis need physical-device testing. No dummy audio or cloud fallback. External companion models have their own licenses and device requirements.

## Build
GitHub Actions performs compilation, lint, the unit-test task, APK signature verification and checksum, then publishes a debug prerelease. There are not yet instrumented device tests. Debug keys can differ between CI runners; uninstall an older preview only after saving any local files if Android rejects an update.

## Related projects

- [AI Reels Studio — Offline Android Reels and Shorts Video Editor](https://github.com/jamesembeddedsystems02-star/AI-video-and-reels-generator)
