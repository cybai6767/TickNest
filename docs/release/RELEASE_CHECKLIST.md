# Zaman 1.0.0 release checklist

Zaman **1.0.0**, version code **4**, was published as source on 6 December 2026 with application ID `io.github.yi435.zaman` and an Apache-2.0 license. The owner signed the APK published on 7 December. F-Droid submission is pending. [GitHub release](https://github.com/yi435/Zaman-offline-Android-study-timer/releases/tag/v1.0.0)

## GitHub release

1. The regression test passed. Android restored and re-exported a long topic and note with both saved sessions intact.
2. The owner’s redraw is installed in both launcher variants and the 512 × 512 Fastlane icon. The original PNG and Apache-2.0 terms are in the repository. [Artwork paths](LICENSING_AUDIT.md#final-artwork)
3. Review public Git details. Earlier commits still contain a personal author email and local machine paths in old documents. The private tester release and tag were removed. The new repository starts from the cleaned history. Keep the archive private because GitHub still serves unreachable artwork there by its old IDs to authenticated requests. Testers with the old app installed can export a backup and restore it into the new app.
4. The 1.0.0 release built with 122 passing tests and zero lint errors. The device checklist below records the remaining physical-phone verification. [Build instructions](../BUILDING.md)
5. The annotated tag `v1.0.0`, release notes and issue tracker are publicly accessible. Active public development starts on 6 December 2026.

## Physical Android device checks

Use the signed release on a test phone or a disposable Android profile with example sessions.

- [ ] Run a one-minute countdown with notifications and exact alarm access enabled. Lock the screen and verify that its completion alert arrives and that Zaman shows the completed session when unlocked.
- [ ] Start the stopwatch. Use its notification to pause, resume, and finish. Check that the state updates and that Finish creates one draft.
- [ ] Save a practice session with a subject and notes. Export a backup and restore it in the test profile. Verify the restored session, text, and totals in Stats.

Record the phone model, Android version, and outcome. The release audit records emulator results separately.

## F-Droid submission

1. F-Droid generally asks for three months of active public development. Its policy lists exceptions for a proven user base, authors who already maintain F-Droid apps, and apps developed for an event. Keep links to public activity from the actual start date. [Inclusion policy](https://f-droid.org/en/docs/Inclusion_Policy/#quality-control)
2. Verify the tag in an anonymous checkout. Copy the recipe to `metadata/io.github.yi435.zaman.yml` in fdroiddata. Set `commit` to the full SHA of the public tag and match the version fields and Apache-2.0 license. The disabled draft can stay visible in the app repository. Remove `Disabled` from the submitting copy when it is ready for the official review. [Disabled draft](../../fdroid/metadata/io.github.yi435.zaman.yml)
3. Run the checks from the fdroiddata checkout.

   ```sh
   fdroid readmeta
   fdroid lint io.github.yi435.zaman
   fdroid build --test --no-tarball --scan-binary --stop io.github.yi435.zaman:4
   ```

4. Once the inclusion policy is met, open a direct merge request titled **New app: Zaman** with the prepared recipe. Include links that document public development or a qualifying exception. Use the upstream-signature route so F-Droid can verify the developer-signed APK. F-Droid reviews the submission. [Submission guide](https://f-droid.org/en/docs/Submitting_to_F-Droid_Quick_Start_Guide/)

[Build recipe and signing](FDROID_COMPATIBILITY.md) · [Release evidence](RELEASE_AUDIT.md)

## After launch

GitHub Releases offers the developer-signed APK and checksum. If F-Droid lists Zaman later, verify its APK signer and test an update before announcing that users can switch channels. [Channel options](FDROID_COMPATIBILITY.md#additional-distribution-channels) Use GitHub Issues for feedback. Useful bug reports include the app version, phone model, Android version and the steps to reproduce the issue. Keep the package ID and release key stable, raise the version code for each update, and test updates and backups before announcing them.
