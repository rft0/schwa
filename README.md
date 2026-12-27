# Schwa

Private voice typing for Android. Tap the bubble next to your keyboard, speak, and your words are typed for you.

Speech is turned into text on the phone itself. There is no account, and what you say never leaves your device. The internet is only used to download a speech model.

## What it does

- Types into other apps with a floating bubble: tap to start and finish, or hold it while you speak
- Works offline once a speech model is downloaded
- Lets you choose, change and delete speech models inside the app
- Removes "um" and "uh", and understands a few English voice commands such as "new line" and "scratch that"
- Has a dictionary for names, and snippets that turn a short phrase into a longer text
- Never rewrites your words by guessing
- Comes in 26 languages

## Speech models

| Model | Download | Made by | Licence |
|---|---|---|---|
| Parakeet TDT 0.6B v3 | 672 MB | NVIDIA | CC BY 4.0 |
| Whisper small | 375 MB | OpenAI | MIT |
| Whisper base | 161 MB | OpenAI | MIT |

The app downloads them from Hugging Face, already converted to the smaller int8 ONNX format for [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx). They are not part of this repository.

## Build it

You need JDK 17 or newer and the Android SDK (API 36). The phone needs Android 9 or later and a 64-bit ARM processor.

```
./gradlew assembleDebug
```

The app ends up in `app/build/outputs/apk/debug/`.

## The accessibility permission

The bubble uses Android's accessibility service to see when a text box is open, where it is, and the text next to the cursor, and to type what you said. It skips password boxes. What it sees is never saved or sent anywhere.

## Credits

Schwa is built with sherpa-onnx, ONNX Runtime, Silero VAD, Jetpack Compose, the Literata and Hanken Grotesk fonts, and Lucide icons. Their licences are in [`licenses`](licenses).

## Licence

Schwa's own code is under the [GNU General Public License v3.0](LICENSE). You can use, change and share it, but if you release a changed version, you have to share its code under the same licence. The projects listed under Credits keep their own licences.
