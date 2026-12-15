# T3 Memo

Android app: record a voice memo, transcribe it on-device with sherpa-onnx, and launch it as a T3 Code thread once the phone is back on Wi-Fi.

## Build

Needs JDK 17 and the Android SDK (platform 35).

```sh
./gradlew assembleDebug
```

The sherpa-onnx AAR is downloaded into `app/libs` on the first build.

## Use

1. Settings → Model: download a speech model (Parakeet TDT 0.6B v3 is the default).
2. Settings → T3 Code: enter the environment address and sign in.
3. Record, review the text, send. Memos wait in the queue until the network allows.

## Release

The `Release` workflow (Actions → Release → Run workflow) builds a signed APK and publishes it as the GitHub release `v<version>`. It needs two repository secrets:

- `SIGNING_KEYSTORE_BASE64`: the release keystore, base64-encoded
- `SIGNING_KEYSTORE_PASSWORD`: its password

The key alias is `t3memo`; set `SIGNING_KEY_ALIAS` in the workflow to use another.
