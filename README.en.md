<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/assets/banner-dark.svg">
  <source media="(prefers-color-scheme: light)" srcset=".github/assets/banner-light.svg">
  <img alt="Ayufa Patches" src=".github/assets/banner-dark.svg" width="100%">
</picture>

<br>
<br>

A personal Morphe patch collection for ad removal and quality-of-life tweaks across Android apps.

<br>

<a href="https://morphe.software/add-source?github=Ayufa/ayufa-patches">
  <img src=".github/assets/add-to-morphe.svg" alt="Add to Morphe" height="44">
</a>

<br>
<br>

<a href="https://github.com/Ayufa/ayufa-patches/releases"><img src="https://img.shields.io/github/v/release/Ayufa/ayufa-patches?include_prereleases&style=flat&label=release&color=2D5BA8&labelColor=1F2328" alt="Release"></a>&nbsp;
<a href="LICENSE"><img src="https://img.shields.io/github/license/Ayufa/ayufa-patches?style=flat&label=license&color=2E9E9B&labelColor=1F2328" alt="License"></a>&nbsp;
<a href="https://github.com/Ayufa/ayufa-patches/issues"><img src="https://img.shields.io/github/issues/Ayufa/ayufa-patches?style=flat&label=issues&color=57606A&labelColor=1F2328" alt="Issues"></a>

<br>

[日本語](README.md) &nbsp;·&nbsp; **English** &nbsp;·&nbsp; [Releases](https://github.com/Ayufa/ayufa-patches/releases) &nbsp;·&nbsp; [Changelog](CHANGELOG.md) &nbsp;·&nbsp; [Sponsors](https://github.com/sponsors/Ayufa)

</div>

---

> [!NOTE]
> These are not official [Morphe patches](https://github.com/MorpheApp/morphe-patches). Patches are tested on personal devices only; use at your own risk.

## Getting Started

1. Tap **Add to Morphe** above to register this repository as a patch source.
2. Prepare the **exact target APK version** listed below (other versions are not supported).
3. Pick the patches you want and build — no upstream patches are required.

## Supported Apps

| App | Version | Patches |
| :--- | :---: | :---: |
| **Simeji** | `23.8` | 14 |
| **Kakao Talk** | `26.10.1` | 79 |
| **Yahoo! Transit** | `8.5.8` | 2 |

<sub>Also includes 1 universal patch (Disable Sentry telemetry).</sub>

### Simeji (`23.8`)

- **In-app toggles** — With 「アプリ内設定画面を追加」 applied, an "Ayufaパッチ設定" entry is added to the bottom of Simeji's **Settings** tab so every patch can be toggled without re-patching (everything enabled by default except VIP spoofing).
- **Signature bypass required on 23.8** — Keep 「変換エンジンの署名検証を回避」 enabled; otherwise `libbaiduime.so` refuses to initialize conversion candidates in re-signed builds.
- **No Google Sign-In** — Re-signed APKs cannot pass Google Sign-In's package + certificate check. Baidu account (ID/password) login is unaffected.
- **Scope of VIP spoofing** — Only on-device features (toolbar customization, VIP parts in custom skins, etc.) are unlocked. Server-side perks such as cloud skins, backup, translation, and AI quotas remain unavailable.

### Kakao Talk (`26.10.1`)

- Includes 79 patches covering chats, Open Chat, profile media, ads, and telemetry. See the full list in the [Japanese README](README.md#パッチ一覧).

### Yahoo! Transit (`8.5.8`)

- Removes banner/native ads, full-screen overlay ads, and the LY linkage promotion modal.
- Video ads are out of scope. The app is distributed as split APKs (XAPK, etc.).

## Patches List

See the auto-generated full list in the [Japanese README](README.md#パッチ一覧).

## FAQ

<details>
<summary>Can I apply these patches to other app versions?</summary>
<br>

No. Each patch is verified against the exact target bytecode, so please match the supported version.

</details>

<details>
<summary>Why does Google Sign-In fail on Simeji?</summary>
<br>

Re-signed APKs cannot pass Google Sign-In's signature verification (package name + certificate), which cannot be bypassed by a patch. Use a Baidu account (ID/password) instead.

</details>

<details>
<summary>Does VIP spoofing unlock cloud skins or AI features?</summary>
<br>

No. Only checks evaluated on-device (toolbar customization, VIP parts in custom skins, etc.) are affected. Server-verified perks remain unavailable.

</details>

<details>
<summary>Do I need the official Morphe patches alongside these?</summary>
<br>

No. These patches work standalone.

</details>

## Reporting Bugs

Please open an issue in [Issues](https://github.com/Ayufa/ayufa-patches/issues) and include:

- App name and version
- Patch release used (e.g. `v1.8.1`)
- APK source and format (single APK / XAPK, etc.)
- Logs, if available

## Building

```bash
./gradlew :patches:buildAndroid
```

The compiled `.mpp` bundle is written to `patches/build/libs/`. Development happens on `dev`, and merging into `main` cuts a stable release (see [docs/UPSTREAM.md](docs/UPSTREAM.md) for upstream tracking details).

## Credits & License

- Built on [Morphe](https://github.com/MorpheApp/) and [morphe-patches-template](https://github.com/MorpheApp/morphe-patches-template)
- Support (optional): [GitHub Sponsors](https://github.com/sponsors/Ayufa)
- License: [GPL-3.0](LICENSE) (see also [NOTICE](NOTICE))
