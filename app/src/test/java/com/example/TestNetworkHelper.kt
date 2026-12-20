package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo

@Suppress("DEPRECATION")
internal fun ensureTestNetworkConnected(context: Context) {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val shadowCm = Shadows.shadowOf(cm)
    val network = cm.activeNetwork ?: ShadowNetwork.newInstance(100).also { net ->
        val info = ShadowNetworkInfo.newInstance(
            NetworkInfo.DetailedState.CONNECTED,
            ConnectivityManager.TYPE_WIFI,
            0,
            true,
            NetworkInfo.State.CONNECTED
        )
        shadowCm.addNetwork(net, info)
        shadowCm.setActiveNetworkInfo(info)
    }
    val caps = ShadowNetworkCapabilities.newInstance()
    Shadows.shadowOf(caps).apply {
        addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
    shadowCm.setNetworkCapabilities(network, caps)
    shadowCm.setDefaultNetworkActive(true)
}
