# Validation checklist

Use a disposable emulator or test phone/SIM with synthetic messages. Real carrier sends can cost money. Do not treat a successful build as proof of carrier or OEM behavior.

## Automated

Run `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` (or `gradlew.bat` on Windows). JVM tests cover numeric OTP extraction, leading zeroes, unrelated numbers, category precedence, multiple-recipient rejection, time boundaries, multipart success order, duplicate callbacks, and failures.

Inspect the packaged/merged manifest: no INTERNET, ACCESS_NETWORK_STATE, contacts permission, accessibility service, or notification-listener service. SMS/WAP receivers and quick-response/autofill services must retain their respective system permissions. Copy and consent activities and send-result receiver must not be exported. App backup must be disabled.

## Device / emulator scenarios

1. **Fresh setup:** Decline role selection, return, and retry. Grant role, deny permissions, and recover via settings. No provider reads should occur before access is granted. Verify the app appears in the role chooser on the target OEM.
   For version 1.0.1, also test a canceled/immediately rejected chooser, **Open default app settings**, selecting Local SMS externally then returning, and upgrading over 1.0 without uninstalling. On iQOO Neo 9 Pro / Android 16, confirm the actual OEM settings route and record any restriction message.
2. **Existing inbox:** Seed messages in the previous SMS app. Switch default, verify threads/unread counts, open a thread, and verify read state in the provider. Check a large inbox and a very long thread.
3. **Receive:** With the app closed but not force-stopped, send an SMS from another test device. On an emulator use `adb -s emulator-5554 emu sms send 5551234 "Your OTP is 001234"`. Verify one stored message and correct body. Test multipart, Unicode, and different senders. Do not attempt to forge the protected SMS_DELIVER broadcast.
4. **Send:** Send a short and a long Unicode SMS to a test SIM. Confirm real reception. Check awaiting/carrier-accepted status. Test no service, insufficient credit, invalid number, permission removal, no default SIM, and dual SIM. Confirm errors do not trigger retries. The emulator does not prove carrier delivery.
5. **Notifications:** On API 33+, deny notification permission and verify inbox still works; grant it through settings. Verify previews default off. Enable previews, then lock the device and verify no body/sender/code is exposed. Test the device's own notification privacy controls.
6. **Copy:** On API 26–30 and API 31+, invoke Copy SMS and Copy OTP from the shade, unlock if prompted, and paste into a test text field. Check exact full content and leading zeroes. Test a message removed by another authorized tool and revoked role. Android 13+ must conceal the sensitive clipboard preview. Clear the clipboard after the test.
7. **Autofill:** Enable through both the app and Android provider settings. In a separate test app use a focused native EditText with `android:autofillHints="smsOTPCode"` and `android:importantForAutofill="yes"`. Receive a synthetic OTP, request autofill, choose Local SMS, confirm target package/sender, and fill. Reject the dialog and verify nothing is filled.
8. **Autofill boundaries:** A password, general numeric field, WebView, unsupported split-code widget, expired code, future-dated code, expired request handle, killed process, disabled feature, or removed SMS role must not disclose a code. Test rotation of the consent screen, lock/unlock, and wrong-sender selection avoidance. Restore your password manager afterward.
9. **External entry:** Open a `smsto:` link with a body. Verify it prefills but never sends automatically. Try multiple recipient separators and an MMS link. Verify phone app's reject-call-with-SMS integration on the intended device.
10. **Role removal:** Switch to another default SMS app while Local SMS is backgrounded. Verify its notifications disappear and read/copy/send/fill no longer work. Switch back and ensure old provider messages remain.
11. **Unsupported MMS:** Send a synthetic MMS to a test SIM. Verify warning behavior and the lack of MMS support. Ask the sender to resend after switching default apps; recovery is not guaranteed.
12. **Privacy/accessibility:** Confirm app screenshots/recents are obscured; no app backup is configured; inspect logcat using synthetic content for unexpected data. Test TalkBack, large fonts, landscape, small screens, dark mode, and keyboard insets. No runtime network requests should be possible from the app UID.

Autofill test fixture example (in a separate Android application, not Local SMS itself):

```xml
<EditText xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/otp"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:hint="Verification code"
    android:inputType="number"
    android:autofillHints="smsOTPCode"
    android:importantForAutofill="yes" />
```

Long-press the field and select Autofill, or call `AutofillManager.requestAutofill(view)` in the fixture. UI presentation and availability vary by platform and keyboard.
