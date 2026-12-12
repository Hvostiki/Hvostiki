# Privacy Policy — Hvostiki (Хвостики)

Effective date: 12.12.2026 · Contact:  hvostikiapp@yandex.ru · Package: com.bobryanskiy.hvostiki

## What we collect
- **Account email** — only if you create an account (Firebase Authentication). Guest mode
  works without any account and without uploading anything.
- **Pet and pair data you create**: pet name, pair name, care stats (hunger/energy/
  cleanliness/happiness), life state and service timestamps. Stored in Google Firestore
  to sync between you and your partner.
- **Diagnostics**: crash reports and technical logs (device model, OS version, app version,
  installation identifier) via Firebase Crashlytics. Retained ~90 days, not linked to your
  pet content.

## What we do NOT collect
Precise location, contacts, photos, files, payment data, advertising identifiers.
No ads, no ad networks, no data brokers. Your email is never stored inside pet/pair
documents and is not visible to your partner.

## Why and legal basis
To provide the service you request: cooperative pet care with realtime sync
(consent / performance of contract). Diagnostics — legitimate interest in stability.

## Who sees it
Only you and your pair partner see pet/pair data. Google (Firebase) processes storage,
auth and diagnostics as our processor. We do not sell or share data with third parties
for their own purposes.

## Retention and deletion
- Pet/pair documents: until you delete them or delete your account.
- In-app "Delete account" removes your Firestore documents (pets, pairs, profile) and
  your Firebase Auth account. Invite codes expire in 5 minutes by design.
- Crashlytics diagnostics: ~90 days automatically.
- Requests: hvostikiapp@yandex.ru

## Children
The app is not directed to children under 13 and does not knowingly collect their data.

## Security
TLS in transit, server-enforced access rules (only owner and active pair partner can
read a pet), no cleartext traffic, no backups of local data to cloud device-transfer.

## Changes
Material changes will be announced in the app listing. Continued use = acceptance.
