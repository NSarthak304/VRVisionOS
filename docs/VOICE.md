# Voice engine

## Gemini APIs used (your own Gemini key, sent as `x-goog-api-key`)
- Speech: `POST /v1beta/interactions` with `gemini-3.8-flash-tts`, one request per sentence, prebuilt voices
  (Kore, Puck, Zephyr, Charon, Fenrir, Leda, Aoede, Orus). The WAV reply (24 kHz mono) is played as it is decoded.
- Transcription: the phone listens until you stop talking (local loudness detector), then sends that one WAV to
  `POST /v1beta/models/gemini-3.8-flash:generateContent` with a "transcribe word for word" instruction.
  Hindi comes back in Devanagari. Nothing is uploaded while nobody speaks.
- Claude is never used for speech. It answers in text only, and only in the Work space.

## Behaviour
- Cloud is optional. STT and TTS fall back to Android independently.
- Bad key or exhausted quota: cloud stays off until the key or voice settings change, or the app restarts.
- Rate limit and server errors: 30 s pause. Network and concurrency errors: 5 s.
- A partly played sentence is not repeated. A recognition that fails mid-sentence asks the user to retry.
- Session counters in the app are local estimates, not billing figures.

## Limits
- This is not full-duplex. The app listens, then speaks; during speech only a local detector listens for interruption.
- The detector measures loudness, so loud noises can interrupt. Voice interruption needs hardware echo cancellation;
  how well it works varies by phone, and must be tested.
- The Android fallback recognizer may be online or offline and controls its own microphone, so the first
  words of an interruption can be lost with it.
- "Auto" language lets Gemini tell English from Hindi; Android uses the device's default language.
- The user's own key is used directly from the phone. Use a key restricted to the needed features with a credit limit.
- No conversation history is kept, so each AI turn is independent.

## Device checklist (none verified yet)
- [ ] Hindi and English: Gemini transcription, Gemini speech, Android fallback
- [ ] Barge-in on speaker, earpiece and headset; no self-interruption
- [ ] Wrong key, exhausted quota, airplane mode
- [ ] Key survives restart; delete works
- [ ] Audio focus with music or a call; leaving the app releases the microphone
- [ ] Camera preview, permission denial, camera taken by another app
