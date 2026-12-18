# aster-crypto-ffi

This crate holds the JNI bindings for the Aster client crypto library, which Aster Messages shares with the other Aster Android apps. It compiles to `libaster_crypto_ffi.so`, and `core-crypto/src/main/kotlin/org/astermail/android/crypto/CryptoNative.kt` loads it at startup.

The app calls one function, `derive_password_hash`, which uses Argon2id to turn a backup passphrase into an encryption key on the device.

`CryptoNative.kt` also declares the shared hashing, vault, identity, and ratchet functions, but the app doesn't call them. If the library is missing, only encrypted backups stop working.

The crate depends only on published crates (argon2, aes-gcm, ed25519-dalek, x25519-dalek, hkdf, hmac, pbkdf2, sha2, base64, rand, zeroize, thiserror, and jni). It doesn't read or embed any secret.

## Build

The build workflow runs the build script on every push. To build the library yourself, install the Android NDK and `cargo-ndk`, and then run the script:

```bash
cargo install cargo-ndk --version 4.1.2 --locked
ANDROID_NDK_HOME=/path/to/ndk bash scripts/build_android.sh
```

The script writes `libaster_crypto_ffi.so` for `arm64-v8a`, `armeabi-v7a`, and `x86_64` into `core-crypto/src/main/jniLibs/`, where Gradle packages it into the APK. To write the libraries somewhere else, set `ANDROID_JNI_DIR`.

The Rust toolchain is pinned in `rust-toolchain.toml`, and the dependencies are locked in `Cargo.lock`. The script remaps local paths out of the binaries so that builds on different machines produce the same output.
