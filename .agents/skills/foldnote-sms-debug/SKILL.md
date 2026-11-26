---
name: foldnote-sms-debug
description: Diagnose Foldnote SMS delivery, inbox refresh, notifications, contacts and SIM selection using Android provider state and privacy-preserving device checks.
---

# Diagnose Foldnote messaging

Start with the reported symptom and the installed version. Distinguish carrier delivery, provider storage, UI refresh and notification presentation. Read the relevant implementation before modifying it.

## Missing messages

Check whether the missing item is SMS, MMS or RCS. RCS conversations received in another app are outside Foldnote's SMS provider workflow. Refresh reloads stored SMS and cannot retrieve an undelivered carrier message.

On a connected authorized device, inspect the SMS role, granted permissions, stopped state and recent process-exit reasons. Confirm that `SMS_DELIVER` resolves to `IncomingSmsReceiver`. A default role and a granted permission alone do not establish successful delivery.

Prefer provider metadata such as message ID, date, type, creator and thread ID. Avoid printing SMS bodies, OTPs, contacts or full notification dumps. Filter device diagnostics before returning tool output. Use synthetic text for tests. A real outbound SMS requires the user's authorization because it contacts a recipient and may incur carrier charges.

Trace the normal receive path through `SmsComponents.kt`, `SmsRepository.insertIncoming`, `IncomingChanges`, and `InboxModel`. Provider callbacks may omit the writing app. The explicit invalidation after insertion covers that case. Preserve foreground refresh and coalesced reloads so repeated observer events do not cancel every in-progress read.

Check search and category filters when a stored message appears absent. Check the conversation timestamp and provider metadata before concluding the UI is stale.

## Phone-specific failures

Vivo/iQOO power management has previously force-stopped this app. Verify current exit records before attributing a new failure to battery settings. The user controls whether to allow background activity. Reopening the app clears a stopped state.

Contact names need Contacts permission and `PhoneDirectory` lookup. SIM selection needs Phone permission and an active subscription. An unavailable explicitly selected SIM must produce an error rather than send using another SIM.

## Notifications and OTPs

Check notification permission, channel importance and the active notification's icon metadata. The launcher icon, monochrome small notification icon and full-colour large notification icon are separate resources.

Keep notification content hidden on the lock screen. Branding refreshes must retain actions, IDs and privacy settings and suppress repeat alerts. Automatic OTP copying must respect the existing awake, unlocked and default-role checks. Reproduce clipboard behavior on the intended phone before claiming it works across OEM versions.

Report what the device demonstrated and what remains uncertain. Use `TESTING.md` for broader device scenarios when relevant.
