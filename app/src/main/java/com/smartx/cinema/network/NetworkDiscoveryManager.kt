package com.smartx.cinema.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class NetworkInterfaceKind {
  HOTSPOT,
  WIFI,
  OTHER,
}

data class DetectedAddress(
  val ipAddress: String,
  val interfaceName: String,
  val kind: NetworkInterfaceKind,
)

data class NetworkStatus(
  val addresses: List<DetectedAddress> = emptyList(),
  val primaryIp: String? = null,
  val hotspotIp: String? = null,
  val wifiIp: String? = null,
  val isMdnsRegistered: Boolean = false,
  val isMdnsHostnameVerified: Boolean = false,
  val verifiedLocalDomain: String? = null,
  val serverPort: Int = 5556,
  val hasNetworkInterface: Boolean = false,
  val statusMessage: String = "Scanning network interfaces…",
) {
  val primaryUrl: String?
    get() = primaryIp?.let { "http://$it:$serverPort" }

  val domainUrl: String?
    get() =
      if (isMdnsHostnameVerified && !verifiedLocalDomain.isNullOrBlank()) {
        "http://$verifiedLocalDomain:$serverPort"
      } else {
        null
      }
}

class NetworkDiscoveryManager(private val context: Context) {

  companion object {
    const val DEFAULT_PORT = 5556
    const val SERVICE_TYPE = "_http._tcp."
    const val SERVICE_NAME = "cinema"
    const val LOCAL_HOSTNAME = "cinema.local"
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val connectivityManager =
    context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
  private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager

  private val _networkStatus = MutableStateFlow(NetworkStatus())
  val networkStatus: StateFlow<NetworkStatus> = _networkStatus.asStateFlow()

  private var networkCallback: ConnectivityManager.NetworkCallback? = null
  private var registrationListener: NsdManager.RegistrationListener? = null
  private var pollJob: Job? = null
  private var activePort: Int = DEFAULT_PORT
  private var isTracking = false

  fun startMonitoring(port: Int = DEFAULT_PORT) {
    activePort = port
    if (isTracking) {
      refreshNow()
      return
    }
    isTracking = true
    registerNetworkCallback()
    registerMdnsService(port)
    pollJob?.cancel()
    pollJob =
      scope.launch {
        while (isActive) {
          refreshInternal()
          delay(5_000L)
        }
      }
  }

  fun stopMonitoring() {
    isTracking = false
    pollJob?.cancel()
    pollJob = null
    unregisterNetworkCallback()
    unregisterMdnsService()
    _networkStatus.value = _networkStatus.value.copy(
      isMdnsRegistered = false,
      isMdnsHostnameVerified = false,
      verifiedLocalDomain = null,
    )
  }

  fun refreshNow() {
    scope.launch { refreshInternal() }
  }

  private suspend fun refreshInternal() = withContext(Dispatchers.IO) {
    val detected = enumerateLocalIpv4Addresses()
    val hotspot = detected.firstOrNull { it.kind == NetworkInterfaceKind.HOTSPOT }?.ipAddress
    val wifi = detected.firstOrNull { it.kind == NetworkInterfaceKind.WIFI }?.ipAddress
    val primary = wifi ?: hotspot ?: detected.firstOrNull()?.ipAddress

    val mdnsVerified = verifyLocalHostnameResolvesToHost(detected.map { it.ipAddress }.toSet())
    val statusMsg =
      when {
        primary == null ->
          "No active Wi-Fi or Hotspot network found. Enable Wi-Fi or Android Hotspot."
        hotspot != null && wifi != null ->
          "Connected to Wi-Fi and Hotspot. Viewers on either network can connect."
        hotspot != null -> "Hotspot active ($hotspot). Ready for viewer connection."
        else -> "Connected to local Wi-Fi ($primary)."
      }

    _networkStatus.value =
      _networkStatus.value.copy(
        addresses = detected,
        primaryIp = primary,
        hotspotIp = hotspot,
        wifiIp = wifi,
        isMdnsHostnameVerified = mdnsVerified,
        verifiedLocalDomain = if (mdnsVerified) LOCAL_HOSTNAME else null,
        serverPort = activePort,
        hasNetworkInterface = detected.isNotEmpty(),
        statusMessage = statusMsg,
      )
  }

  private fun enumerateLocalIpv4Addresses(): List<DetectedAddress> {
    val results = mutableListOf<DetectedAddress>()
    try {
      val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
      while (interfaces.hasMoreElements()) {
        val ni = interfaces.nextElement()
        if (!ni.isUp || ni.isLoopback || ni.isPointToPoint) continue
        val name = ni.name.lowercase()
        // Skip cellular/tunnel virtual interfaces
        if (name.startsWith("rmnet") || name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("dummy")) {
          continue
        }
        val addrs = ni.inetAddresses
        while (addrs.hasMoreElements()) {
          val addr = addrs.nextElement()
          if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
            val ip = addr.hostAddress ?: continue
            val kind = classifyInterface(name, ip)
            results.add(DetectedAddress(ipAddress = ip, interfaceName = ni.name, kind = kind))
          }
        }
      }
    } catch (_: Exception) {
      // Ignore transient interface enumeration errors
    }
    return results.distinctBy { it.ipAddress }
  }

  private fun classifyInterface(name: String, ip: String): NetworkInterfaceKind {
    if (
      name.contains("ap") ||
        name.contains("swlan") ||
        name.contains("softap") ||
        name == "wlan1" ||
        ip.startsWith("192.168.43.") ||
        ip.startsWith("192.168.49.")
    ) {
      return NetworkInterfaceKind.HOTSPOT
    }
    if (name.startsWith("wlan") || name.startsWith("eth") || name.startsWith("en")) {
      return NetworkInterfaceKind.WIFI
    }
    return NetworkInterfaceKind.OTHER
  }

  private fun verifyLocalHostnameResolvesToHost(hostIps: Set<String>): Boolean {
    if (hostIps.isEmpty() || !_networkStatus.value.isMdnsRegistered) return false
    return try {
      val resolved = InetAddress.getAllByName(LOCAL_HOSTNAME)
      resolved.any { addr -> addr is Inet4Address && addr.hostAddress in hostIps }
    } catch (_: Exception) {
      false
    }
  }

  private fun registerNetworkCallback() {
    try {
      val request =
        NetworkRequest.Builder()
          .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
          .build()
      val cb =
        object : ConnectivityManager.NetworkCallback() {
          override fun onAvailable(network: Network) {
            refreshNow()
          }

          override fun onLost(network: Network) {
            refreshNow()
          }

          override fun onLinkPropertiesChanged(
            network: Network,
            linkProperties: android.net.LinkProperties,
          ) {
            refreshNow()
          }
        }
      networkCallback = cb
      connectivityManager.registerNetworkCallback(request, cb)
    } catch (_: Exception) {
      // Fallback polling continues regardless
    }
  }

  private fun unregisterNetworkCallback() {
    networkCallback?.let { cb ->
      try {
        connectivityManager.unregisterNetworkCallback(cb)
      } catch (_: Exception) {}
    }
    networkCallback = null
  }

  private fun registerMdnsService(port: Int) {
    val manager = nsdManager ?: return
    unregisterMdnsService()
    try {
      val serviceInfo =
        NsdServiceInfo().apply {
          serviceName = SERVICE_NAME
          serviceType = SERVICE_TYPE
          setPort(port)
        }
      val listener =
        object : NsdManager.RegistrationListener {
          override fun onServiceRegistered(info: NsdServiceInfo) {
            _networkStatus.value = _networkStatus.value.copy(isMdnsRegistered = true)
            refreshNow()
          }

          override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
            _networkStatus.value =
              _networkStatus.value.copy(
                isMdnsRegistered = false,
                isMdnsHostnameVerified = false,
                verifiedLocalDomain = null,
              )
          }

          override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
            _networkStatus.value =
              _networkStatus.value.copy(
                isMdnsRegistered = false,
                isMdnsHostnameVerified = false,
                verifiedLocalDomain = null,
              )
          }

          override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
      registrationListener = listener
      manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
    } catch (_: Exception) {
      _networkStatus.value = _networkStatus.value.copy(isMdnsRegistered = false)
    }
  }

  private fun unregisterMdnsService() {
    val manager = nsdManager ?: return
    registrationListener?.let { listener ->
      try {
        manager.unregisterService(listener)
      } catch (_: Exception) {}
    }
    registrationListener = null
  }
}
