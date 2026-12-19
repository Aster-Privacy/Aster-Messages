<p align="left">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/aster_messages_logo_dark.png">
    <img alt="Aster Messages" src="assets/aster_messages_logo_light.png" width="320">
  </picture>
</p>

Aster Messages is a free, open source SMS and MMS app for Android. It has no ads, analytics, or tracking, and it never uploads your messages anywhere.

You don't need an account. Install the app from [Google Play](https://play.google.com/store/apps/details?id=org.astermail.messages), make it your default messaging app, and the conversations already on your phone appear right away.

## How it works

Aster Messages keeps your texts in your phone's own message store, the same place Android already keeps them. Switching to the app doesn't copy or move anything, and if you switch away later, every conversation stays where it was. A text goes from your phone to your carrier and nowhere else.

The app goes online only for features you choose:

- Signing in to an [Aster Mail](https://aster.me) account or creating one, so your theme follows you between apps. Creating an account, and sometimes signing in, also loads a Cloudflare Turnstile check.
- Business logos and link previews, which are both off by default.
- Chat wallpapers from `aster-wallpapers.pages.dev`. The app downloads thumbnails as you scroll and the full photo when you tap it.

SMS and MMS are carrier protocols, and neither one is encrypted in transit.

## Getting started

Aster Messages runs on Android 10 or later. To build it yourself, install [JDK 17](https://adoptium.net) and the Android SDK with platform 37, and then run:

```bash
git clone https://github.com/Aster-Privacy/Aster-Messages.git
cd Aster-Messages
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. Encrypted backups use the Rust library in [`rust/aster-crypto-ffi`](rust/aster-crypto-ffi), and its README explains how to build it.

## Community

Join our [Discord](https://discord.gg/R4XqRUfgWZ) to share feedback and ask questions. You can also find us on [X](https://x.com/AsterPrivacy) and [Reddit](https://www.reddit.com/r/AsterPrivacy).

If you have a question, email us at [hello@astermail.org](mailto:hello@astermail.org). To report a security issue, email [security@astermail.org](mailto:security@astermail.org) instead. **Don't open a public issue for security vulnerabilities.** Read [`SECURITY.md`](SECURITY.md) for the full disclosure process.

## Contributing

To report a bug or suggest a feature, [open an issue](https://github.com/Aster-Privacy/Aster-Messages/issues/new/choose). Before you open a pull request, read [`CONTRIBUTING.md`](https://github.com/Aster-Privacy/.github/blob/main/CONTRIBUTING.md).

Aster Messages is licensed under the [GNU Affero General Public License v3.0](LICENSE). The bundled fonts and emoji data have their own licenses, listed in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md). By contributing to any Aster repository, you agree that your contributions are licensed under [AGPL v3](https://www.gnu.org/licenses/agpl-3.0.en.html).
