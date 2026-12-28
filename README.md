<h1 align="center">UnderGram</h1>

<p align="center">
  A blue-black Telegram client for Android with a custom look and a set of extra privacy-style tools.
</p>

UnderGram is a fork of [exteraGram](https://github.com/exteraSquad/exteraGram), which itself is built on the
[official Telegram Android sources](https://github.com/DrKLO/Telegram).
The application keeps the exteraGram feature set and adds the UnderGram visual identity and tools described below.

## What UnderGram adds

- **Blue-black default theme** — `UnderGram Blue` is used for both day and night mode on a fresh install.
- **Photo-derived themes** — built-in `Laser`, `Ember`, `Cove` and `Marple` themes, selectable in
  *Settings → exteraGram Preferences → Appearance → Themes*.
- **Font picker** — *Appearance → Font* lets you switch the whole app to `Inter`, `Manrope`, `Rubik`
  or `JetBrains Mono` without restarting.
- **Floating pill bottom navigation** — the default bottom bar is the floating pill style with circular
  highlight and hidden labels (all of this can still be changed in *Appearance → Bottom navigation*).
- **Deleted messages archive** — *Settings → exteraGram Preferences → Deleted messages* shows messages
  that were deleted after they had already reached this device. The archive is stored locally in
  `undergram_deleted.db`; it can be disabled in *General* settings and cleared from the archive screen.
- **Phone number masking** — *General → Mask Other Users' Phone Numbers* hides other people's numbers in
  profiles and search results on this device, in addition to the existing "Hide Phone Number" option for
  your own account.

### Honest limitations

- The deleted messages archive is **local only**. It can save a message only if that message was already
  loaded and stored on this phone before deletion. It cannot recover messages that were never delivered
  to this device, and it cannot fetch deleted content from Telegram servers.
- Phone number masking and the existing profile number toggle are **display-only** changes on this
  device. They do not reveal numbers hidden by other users and they do not change what other people see.
  Telegram decides server-side which phone numbers are visible.

## Building

The repository includes a GitHub Actions workflow at `.github/workflows/build.yml` that builds the
`lite` ARM64 release APK (`:TMessagesProj:assembleLiteArm64Release`) and uploads it as an artifact.
Tag pushes (`v*`) also publish a GitHub Release.

### Telegram API keys

A normal build compiles with placeholder API credentials, but signing in to Telegram requires your own
`api_id` and `api_hash` from <https://my.telegram.org> → *API development tools*.
Add them as repository secrets so the workflow writes them into `API_KEYS`:

| Secret | Purpose |
| --- | --- |
| `TELEGRAM_API_ID` | `api_id` from my.telegram.org |
| `TELEGRAM_API_HASH` | `api_hash` from my.telegram.org |
| `GOOGLE_MAPS_API_KEY` | optional Google Maps key |
| `UNDERGRAM_KEYSTORE_BASE64` | optional Base64 of your signing keystore |
| `UNDERGRAM_KEYSTORE_PASSWORD` | keystore password |
| `UNDERGRAM_KEY_ALIAS` | key alias |
| `UNDERGRAM_KEY_PASSWORD` | key password |

Without a keystore secret the workflow generates an ephemeral signing key, so each build will have a
different signature and Android will require uninstalling the previous build before installing the next.
Store your keystore in the secrets above to keep a stable signature.

## Credits and license

- Based on [exteraGram](https://github.com/exteraSquad/exteraGram) by the exteraGram authors. All original
  copyright headers and notices are kept.
- Built on Telegram Android sources by DrKLO and contributors.
- Bundled fonts: [Inter](https://github.com/rsms/inter),
  [Manrope](https://github.com/sharanda/manrope), [Rubik](https://github.com/googlefonts/rubik) and
  [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono), all under the SIL Open Font License 1.1.
  License texts are included in `TMessagesProj/src/main/assets/fonts/ug/licenses/`.
- UnderGram is licensed under the GNU GPL v3 or later, with the additional terms in
  [`ADDITIONAL_TERMS.md`](ADDITIONAL_TERMS.md). See [`LICENSE`](LICENSE).

UnderGram is not affiliated with Telegram or with the exteraGram team.
