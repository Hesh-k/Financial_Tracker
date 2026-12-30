# Set up Google Drive backup

Google only lets an app use Drive after its owner registers it. This is free and is done once. Until then, "Connect Google Drive" will not work, but saving a backup file from Settings does.

1. Open [Google Cloud Console](https://console.cloud.google.com/) and create a project, for example "Financial Tracker".
2. Go to **APIs & Services > Library**, find **Google Drive API** and choose **Enable**.
3. Go to **Google Auth Platform** and choose **Get started**. Enter an app name and your email, and choose **External** as the audience.
4. Under **Data access**, add the scope `https://www.googleapis.com/auth/drive.file`. It only covers files this app creates.
5. Under **Clients**, choose **Create client**, then **Android**, and enter:
   - Package name: `com.financialtracker.app`
   - SHA-1: `73:7A:93:69:48:EE:C5:F5:62:AD:51:C6:B8:8D:2D:BE:EC:8E:FD:32`
6. Under **Audience**, choose **Publish app**, so the status is **In production**. In "Testing", Google ends the connection after 7 days and automatic backups stop.
7. In the app, open **Settings > Connect Google Drive** and choose your account.

The SHA-1 identifies the app's permanent signing key. It is not a secret.

Backups go to a folder named "Financial Tracker backups" in your Drive. The app keeps the newest 30. They are not encrypted, so anyone who can open your Google account can read them.
