package com.alipaybd.site.network;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Live network connectivity monitor using NetworkCallback on API 21+ with BroadcastReceiver
 * fallback for API 20.
 */
public final class NetworkMonitor {

    public interface Listener {
        void onNetworkChanged(boolean isOnline, @NonNull String transportLabel);
    }

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Set<Listener> listeners = new CopyOnWriteArraySet<>();

    private ConnectivityManager.NetworkCallback networkCallback;
    private BroadcastReceiver legacyReceiver;
    private boolean registered = false;

    public NetworkMonitor(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
    }

    public void addListener(@NonNull Listener listener) {
        listeners.add(listener);
        listener.onNetworkChanged(isOnline(appContext), getTransportLabel(appContext));
    }

    public void removeListener(@NonNull Listener listener) {
        listeners.remove(listener);
    }

    public synchronized void start() {
        if (registered) {
            return;
        }
        ConnectivityManager cm = (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(@NonNull Network network) {
                    notifyListeners();
                }

                @Override
                public void onLost(@NonNull Network network) {
                    notifyListeners();
                }

                @Override
                public void onCapabilitiesChanged(@NonNull Network network, @NonNull NetworkCapabilities caps) {
                    notifyListeners();
                }
            };
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    cm.registerDefaultNetworkCallback(networkCallback);
                } else {
                    NetworkRequest request = new NetworkRequest.Builder()
                            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                            .build();
                    cm.registerNetworkCallback(request, networkCallback);
                }
                registered = true;
            } catch (Exception e) {
                registerLegacyReceiver();
            }
        } else {
            registerLegacyReceiver();
        }
    }

    @SuppressWarnings("deprecation")
    private void registerLegacyReceiver() {
        legacyReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                notifyListeners();
            }
        };
        try {
            appContext.registerReceiver(legacyReceiver, new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION));
            registered = true;
        } catch (Exception ignored) {
        }
    }

    public synchronized void stop() {
        if (!registered) {
            return;
        }
        ConnectivityManager cm = (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && networkCallback != null && cm != null) {
            try {
                cm.unregisterNetworkCallback(networkCallback);
            } catch (Exception ignored) {
            }
            networkCallback = null;
        }
        if (legacyReceiver != null) {
            try {
                appContext.unregisterReceiver(legacyReceiver);
            } catch (Exception ignored) {
            }
            legacyReceiver = null;
        }
        registered = false;
    }

    private void notifyListeners() {
        mainHandler.post(() -> {
            boolean online = isOnline(appContext);
            String label = getTransportLabel(appContext);
            for (Listener l : listeners) {
                l.onNetworkChanged(online, label);
            }
        });
    }

    @SuppressWarnings("deprecation")
    public static boolean isOnline(@NonNull Context context) {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network active = cm.getActiveNetwork();
            if (active == null) {
                return false;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } else {
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        }
    }

    @SuppressWarnings("deprecation")
    @NonNull
    public static String getTransportLabel(@NonNull Context context) {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return "Offline";
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network active = cm.getActiveNetwork();
            if (active == null) {
                return "Offline";
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                return "Offline";
            }
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                return "Wi-Fi";
            }
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                return "Mobile Data";
            }
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                return "Ethernet";
            }
            return "Connected";
        } else {
            NetworkInfo info = cm.getActiveNetworkInfo();
            if (info == null || !info.isConnected()) {
                return "Offline";
            }
            int type = info.getType();
            if (type == ConnectivityManager.TYPE_WIFI) {
                return "Wi-Fi";
            }
            if (type == ConnectivityManager.TYPE_MOBILE) {
                return "Mobile Data";
            }
            return "Connected";
        }
    }
}
