# Ali Pay BD — Android SMS Payment & Device Monitor

Native Java Android application (`com.alipaybd.site`) for automated SMS payment collection, manual payment entry, offline-resilient upload queueing, and real-time merchant device telemetry with `https://alipaybd.site`.

## Architecture
- `auth/` — `SessionManager` (email, device key, UID, stable lowercase hex `ANDROID_ID` `device_ip`, last sync cache, preferences)
- `data/` — `DbHelper` (`SQLiteOpenHelper`), `MessageDao`, `MessageModel`
- `network/` — `ApiConfig`, `ApiService` (`HttpURLConnection`, form-urlencoded), `ApiResult`, `NetworkMonitor`
- `sync/` — `DeviceStatusCollector`, `SyncManager`, `QueueProcessor` (exponential backoff), `HeartbeatScheduler`, `PaySmsService`
- `receiver/` — `SmsReceiver` (priority 999, `goAsync()`), `BootReceiver`
- `util/` — `PaymentMethods` (17 core methods, 8 Bangla QR variants, Other), `SmsParser`, `TimeUtils`, `Permissions`, `Animations`
- `ui/` — `SplashActivity`, `LoginActivity`, `MainActivity`, `DashboardFragment`, `MessagesFragment`, `MessageListFragment`, `ManualAddFragment`, `SettingsFragment`, and bottom sheets

## How to Build & Test
1. Open in Android Studio (JDK 11+, Gradle) or run from terminal:
   ```bash
   gradle assembleDebug
   gradle :app:testDebugUnitTest
   ```
2. Install on an emulator or device and sign in with your Ali Pay BD merchant email and Device Key.
3. Grant SMS, Location, and Notification permissions in the rationale flow.
4. Test incoming payment SMS in the Android Emulator:
   ```bash
   adb emu sms send bkash "You have received Tk 500 from 01712345678. TrxID ABC123XYZ"
   ```
5. Verify unknown-sender SMS are captured and synced to `/api/add-data` in the background while remaining hidden from the user-facing Pending/Completed lists (`is_known_method = 0`).
