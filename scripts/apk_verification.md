
## Verify the APK

Before you install the APK, you can confirm that Aster Privacy signed it. Run this command with `apksigner` from the Android SDK build tools:

```
apksigner verify --print-certs Aster-Messages.apk
```

The package name is `org.astermail.messages`, and the certificate SHA-256 digest must be:

```
02:D7:CE:C3:1D:17:60:53:C4:DA:EE:7F:B3:0E:83:9F:18:28:1B:C7:24:38:C5:00:0F:11:67:E8:B6:01:EB:1C
```

Copies from Google Play are signed by Google Play and carry a different certificate.
