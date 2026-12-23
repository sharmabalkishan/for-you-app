# For You — chat message push

This trusted Firebase Function sends a push notification whenever a document is
created at `chats/{chatId}/messages/{messageId}`. It supports current messages
and older app versions that still write to this same Firestore path. The
recipient is resolved from `receiverId`, or from message/chat
`participantUids` when an older message does not include `receiverId`.

The function reads the recipient's `users/{uid}.fcmToken` (and optionally
`fcmTokens`) and sends a high-priority FCM notification with the chat ID and
sender ID so the Android app can open the correct conversation.

## Deploy

1. Confirm the Firebase project selected in your terminal is the same project
   used by the Android app's `google-services.json`.
2. Install Firebase CLI and sign in with an account that can deploy Functions.
3. From the repository root run:

   ```sh
   cd functions
   npm install
   npm run lint
   cd ..
   firebase use <your-firebase-project-id>
   firebase deploy --only functions:notifyChatMessageCreated
   ```

4. In Firebase Console, ensure the project has the required billing plan for
   Cloud Functions deployment and that Cloud Messaging is enabled.
5. Test by sending a message from an older app install to a user who has
   signed in to the current app at least once and granted notification
   permission.

## Compatibility and data safety

- The function only watches the shared `chats/{chatId}/messages` collection.
  An old app using a different Firebase project, Firestore database, or
  collection path cannot be observed by this trigger.
- A receiver must have a current FCM token registered in their user document.
  Old app installs do not need a code update if they already write messages to
  the shared Firestore path; the receiving device should use the current app.
- This function does not delete user accounts, profiles, chats, messages, or
  posts. It removes only invalid FCM registration tokens after Firebase
  reports them as permanently unregistered.
- Firestore retention is controlled separately by Firebase security rules,
  console/admin access, scheduled TTL policies, and account-deletion code.
  This function is not a backup and cannot guarantee permanent storage. Keep
  independent backups/exports for important user data and never run destructive
  migrations without a verified backup.
- The Android app's existing notification channel and Android notification
  permission settings still apply. Users can mute notifications at OS level.
