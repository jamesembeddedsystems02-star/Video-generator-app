# Knowledge Universe Video Studio

Android client for the existing password-protected Colab video generation backend (Kokoro ONNX, Cairo and FFmpeg).

1. Run the previously supplied HIL_Video_Studio_Colab.ipynb in Google Colab with CPU runtime and a private password.
2. Copy the HTTPS Gradio share URL into the app and sign in as studio.
3. Generate narration, review the contact sheet, and render the video. Download MP4 and subtitles.

A running backend is required. This application does not render offline. The Colab notebook is distributed separately; no credentials or API keys belong in this public repository.

## APK
The GitHub Actions workflow runs compilation, lint, unit-test task, signature verification and checksum generation. Download the HIL-Video-Studio-debug-APK artifact from a successful run. Debug builds are for testing, not Play Store release. The unit-test task alone does not prove functional test coverage; device and backend integration tests remain necessary.
