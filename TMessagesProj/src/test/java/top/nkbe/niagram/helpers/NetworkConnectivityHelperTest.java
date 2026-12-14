package top.nkbe.niagram.helpers;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NetworkConnectivityHelperTest {

    @Test
    public void isCapabilitiesOnline_recognizesVpnAndUnvalidatedInternetBehindFirewall() {
        // Active VPN/Wi-Fi with NET_CAPABILITY_INTERNET and not suspended (even if not VALIDATED) is online.
        assertTrue(NetworkConnectivityHelper.isCapabilitiesOnline(true, true, true, true));
        assertTrue(NetworkConnectivityHelper.isCapabilitiesOnline(true, true, true, false));
        assertTrue(NetworkConnectivityHelper.isCapabilitiesOnline(true, false, true, true));

        // Suspended or missing capabilities is offline.
        assertFalse(NetworkConnectivityHelper.isCapabilitiesOnline(true, true, false, true));
        assertFalse(NetworkConnectivityHelper.isCapabilitiesOnline(false, true, true, true));
        assertFalse(NetworkConnectivityHelper.isCapabilitiesOnline(true, false, true, false));
    }

    @Test
    public void isNetworkOnlineWithFallback_honorsCapabilitiesEvenWhenLegacyNetworkInfoStale() {
        // VPN or Android 14+ handover where legacy NetworkInfo is null/false but NetworkCapabilities says online.
        assertTrue(NetworkConnectivityHelper.isNetworkOnlineWithFallback(true, true, false));
        // Legacy fallback keeps working when NetworkCapabilities is unavailable or transitioning.
        assertTrue(NetworkConnectivityHelper.isNetworkOnlineWithFallback(true, false, true));
        assertTrue(NetworkConnectivityHelper.isNetworkOnlineWithFallback(false, false, true));
        assertFalse(NetworkConnectivityHelper.isNetworkOnlineWithFallback(true, false, false));
        assertFalse(NetworkConnectivityHelper.isNetworkOnlineWithFallback(false, false, false));
    }

    @Test
    public void wifiAndAutodownloadClassification_handlesVpnOverWifiAndMeteredStates() {
        // VPN active over Wi-Fi has Wi-Fi transport capability even if legacy NetworkInfo.getType() is TYPE_VPN.
        assertTrue(NetworkConnectivityHelper.isWifiOrEthernet(true, true, true, false));
        assertFalse(NetworkConnectivityHelper.isWifiOrEthernet(true, true, false, true));
        assertTrue(NetworkConnectivityHelper.isWifiOrEthernet(false, false, true, true));

        assertEquals(NetworkConnectivityHelper.NETWORK_TYPE_WIFI,
            NetworkConnectivityHelper.resolveAutodownloadNetworkType(true, false, false));
        assertEquals(NetworkConnectivityHelper.NETWORK_TYPE_MOBILE,
            NetworkConnectivityHelper.resolveAutodownloadNetworkType(true, true, false));
        assertEquals(NetworkConnectivityHelper.NETWORK_TYPE_ROAMING,
            NetworkConnectivityHelper.resolveAutodownloadNetworkType(false, false, true));
        assertEquals(NetworkConnectivityHelper.NETWORK_TYPE_MOBILE,
            NetworkConnectivityHelper.resolveAutodownloadNetworkType(false, false, false));
    }

    @Test
    public void isSignificantNetworkTransition_detectsHandleVpnAndTransportChanges() {
        // Switching Wi-Fi AP or turning VPN ON/OFF changes Network handle even when online=true and type=WIFI.
        assertTrue(NetworkConnectivityHelper.isSignificantNetworkTransition(
            1000L, true, true, NetworkConnectivityHelper.NETWORK_TYPE_WIFI, NetworkConnectivityHelper.NETWORK_TYPE_WIFI, 100L, 200L
        ));
        // Same handle, same type, same online state -> redundant capability chatter.
        assertFalse(NetworkConnectivityHelper.isSignificantNetworkTransition(
            1000L, true, true, NetworkConnectivityHelper.NETWORK_TYPE_WIFI, NetworkConnectivityHelper.NETWORK_TYPE_WIFI, 100L, 100L
        ));
        // Offline -> online or Wi-Fi -> Mobile always significant.
        assertTrue(NetworkConnectivityHelper.isSignificantNetworkTransition(
            1000L, false, true, NetworkConnectivityHelper.NETWORK_TYPE_MOBILE, NetworkConnectivityHelper.NETWORK_TYPE_MOBILE, 100L, 100L
        ));
        assertTrue(NetworkConnectivityHelper.isSignificantNetworkTransition(
            1000L, true, true, NetworkConnectivityHelper.NETWORK_TYPE_WIFI, NetworkConnectivityHelper.NETWORK_TYPE_MOBILE, 100L, 100L
        ));
        assertTrue(NetworkConnectivityHelper.isSignificantNetworkTransition(
            -1L, true, true, NetworkConnectivityHelper.NETWORK_TYPE_WIFI, NetworkConnectivityHelper.NETWORK_TYPE_WIFI, 0L, 0L
        ));
    }

    @Test
    public void shouldFallbackToSystemDns_fallsBackWheneverDohHasNoAnswers() {
        assertTrue(NetworkConnectivityHelper.shouldFallbackToSystemDns(0));
        assertTrue(NetworkConnectivityHelper.shouldFallbackToSystemDns(-1));
        assertFalse(NetworkConnectivityHelper.shouldFallbackToSystemDns(1));
    }
}
