# DSH Mobile Privacy Policy

Last updated: December 29, 2026

**DSH Mobile** is an independent open-source Android companion (GNU GPL v3.0) for your own local DeepSeek Harness (DSH) installation. The developer does not collect, store, sell or share user data.

## 1. Data handled by the app

- **Connection to your host.** The app connects only to the DeepSeek Harness host you explicitly pair (over LAN, VPN such as Tailscale, or your own relay). Device credentials and certificate pins are stored encrypted on the phone using Android Keystore.
- **Chats and attachments.** Prompts, agent replies and attachments you choose to send travel solely between your phone and your computer. The developer has no access to your chats, files or model credentials.
- **On-device voice input (`tinyasr`).** When you tap the microphone, speech recognition runs **strictly on-device** using the bundled Telegram `tinyasr` (`en-ru-uk`) model. Audio stays in RAM during dictation, is never saved to storage and is never uploaded to any cloud service.
- **Camera (QR scanner).** Camera permission is requested only when you tap to scan a pairing QR code or attach a photo. QR decoding runs offline via CameraX and ZXing.

## 2. No analytics, ads or third-party trackers

DSH Mobile contains **no** ads, analytics SDKs, crash telemetry or Google Play Services / Firebase.

## 3. Android permissions

- `INTERNET` and `ACCESS_NETWORK_STATE` – communicating with your DSH host and detecting network changes.
- `CAMERA` – optional, for QR pairing and photo attachments.
- `RECORD_AUDIO` – optional, for offline voice dictation (`tinyasr`).
- `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED` – optional alerts for phone-started task completion and agent questions.

## 4. Deleting data

Tap "Forget connection" in Settings or uninstall the app to erase all local credentials, drafts and cached history.

## 5. Developer and Contact

Developer: Individual Entrepreneur Pavel Alekseevich Logachev (TIN / INN 773129209311, OGRNIP 326774600863274)  
Project repository: <https://github.com/pavel-logachev/dsh-mobile>  
Privacy inquiries: `pavel@logachev.net`
