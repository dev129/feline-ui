# android-release-files

Hand-over branch for Feline UI for Android releases. **Don't install anything from here**: real
releases are on the [Releases page](https://github.com/dev129/feline-ui/releases) and
[feline-ui.vercel.app/android](https://feline-ui.vercel.app/android).

- `<version>/Feline-UI-Android-<version>-unsigned-ci.apk`: CI build waiting for the signature
- `<version>/Feline-UI-Android-<version>.apk`: signed with the permanent Feline UI key, waiting for the
  release gate (upgrade test on Android 8.0 and 14), which publishes it
- `baseline/upgrade-baseline.apk`: Feline UI for Android 3.1.0 re-signed with the permanent key. It is
  only the "old version" in the first upgrade test (3.1.0 was test-signed).

The signing key is never in this repository. Its certificate SHA-256 is pinned in
`android/signing-cert.sha256` on main.
