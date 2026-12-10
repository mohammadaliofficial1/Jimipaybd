# Ali Pay BD ProGuard / R8 Rules
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes SourceFile,LineNumberTable

# Keep model classes and ViewBinding classes
-keep class com.alipaybd.site.data.** { *; }
-keep class com.alipaybd.site.network.** { *; }
-keep class com.alipaybd.site.util.PaymentMethods** { *; }

# Google Play Services Location
-keep class com.google.android.gms.location.** { *; }
-dontwarn com.google.android.gms.**

# Keep BroadcastReceivers and Services
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.app.Service
