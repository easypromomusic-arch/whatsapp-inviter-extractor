# WhatsApp Inviter Extractor V2

Android app for extracting names associated with the visible INVITER label in WhatsApp and WhatsApp Business.

## Features
- Live extraction from visible WhatsApp accessibility text.
- Automatic list scrolling while live extraction is running.
- Start, Pause, Resume and Stop controls.
- Screenshot OCR using Google ML Kit.
- Duplicate removal and local result storage.
- Copy, TXT export and CSV export.

## Privacy
- Extracted names are stored locally in the app's private preferences.
- The app does not upload extracted names.
- The app does not create, edit, sync or delete contacts.
- Accessibility access is optional and must be enabled by the user.
- Live extraction is limited to WhatsApp and WhatsApp Business.

## Accuracy note
WhatsApp accessibility layouts vary by version and device. The live scanner looks for the INVITER label and checks adjacent visible text for a possible name. If WhatsApp does not expose the label or adjacent name, use Screenshot OCR and review the results.

## Build
GitHub Actions builds an ARM64 debug APK. Open Actions, run "Build WhatsApp Inviter Extractor V2", then download the artifact named WhatsApp-Inviter-Extractor-V2-APK.
