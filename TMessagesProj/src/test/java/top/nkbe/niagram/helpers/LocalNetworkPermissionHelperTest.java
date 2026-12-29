package top.nkbe.niagram.helpers;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocalNetworkPermissionHelperTest {

    @Test
    public void rfc1918AndLocalIpv4AreDetected() {
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("192.168.31.2"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("10.0.0.1"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("172.16.0.1"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("172.31.255.254"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("169.254.1.1"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("100.64.0.1"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("100.127.255.254"));

        // Boundaries and public IPv4
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("172.15.255.255"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("172.32.0.1"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("192.169.0.1"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("100.63.255.255"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("100.128.0.1"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("1.1.1.1"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("149.154.167.50"));
    }

    @Test
    public void loopbackAddressesAreExcluded() {
        assertTrue(LocalNetworkPermissionHelper.isLoopbackAddress("127.0.0.1"));
        assertTrue(LocalNetworkPermissionHelper.isLoopbackAddress("127.1.2.3"));
        assertTrue(LocalNetworkPermissionHelper.isLoopbackAddress("::1"));
        assertTrue(LocalNetworkPermissionHelper.isLoopbackAddress("[::1]"));
        assertTrue(LocalNetworkPermissionHelper.isLoopbackAddress("localhost"));
        assertTrue(LocalNetworkPermissionHelper.isLoopbackAddress("foo.localhost"));
        assertTrue(LocalNetworkPermissionHelper.isLoopbackAddress("::ffff:127.0.0.1"));

        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("127.0.0.1"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("127.1.2.3"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("::1"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("[::1]"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("localhost"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("foo.localhost"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("::ffff:127.0.0.1"));
    }

    @Test
    public void ipv6LocalAndMappedLiteralsAreDetected() {
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("fd00::1"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("[fc12::1]"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("fe80::1"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("fe80::1%wlan0"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("::ffff:192.168.31.10"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("0:0:0:0:0:ffff:192.168.31.10"));

        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("::ffff:1.1.1.1"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("2606:4700:4700::1111"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("240e:3b7:1234:5678::1"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("::"));
    }

    @Test
    public void localAndPublicHostnamesAreClassified() {
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("clash.local"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("router.lan"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("openwrt"));
        assertTrue(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("mybox.home.arpa"));

        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("proxy.example.com"));
        assertFalse(LocalNetworkPermissionHelper.isStaticLocalNetworkAddress("ck2ut7v3g5zudnjw.top"));
    }

    @Test
    public void prefixMatchingHandlesOnLinkSubnetsAndRejectsDefaultRoute() {
        byte[] ipv6Addr = LocalNetworkPermissionHelper.parseIpLiteralBytes("240e:3b7:1234:5678::100");
        byte[] ipv6Prefix = LocalNetworkPermissionHelper.parseIpLiteralBytes("240e:3b7:1234:5678::2");
        byte[] ipv6Other = LocalNetworkPermissionHelper.parseIpLiteralBytes("240e:3b7:1234:5679::100");
        assertNotNull(ipv6Addr);
        assertNotNull(ipv6Prefix);
        assertNotNull(ipv6Other);
        assertTrue(LocalNetworkPermissionHelper.isAddressInPrefix(ipv6Addr, ipv6Prefix, 64));
        assertFalse(LocalNetworkPermissionHelper.isAddressInPrefix(ipv6Other, ipv6Prefix, 64));
        assertFalse(LocalNetworkPermissionHelper.isAddressInPrefix(ipv6Addr, ipv6Prefix, 0));

        byte[] ipv4Addr = LocalNetworkPermissionHelper.parseIpLiteralBytes("192.168.31.77");
        byte[] ipv4Prefix = LocalNetworkPermissionHelper.parseIpLiteralBytes("192.168.31.1");
        byte[] ipv4Other = LocalNetworkPermissionHelper.parseIpLiteralBytes("192.168.32.77");
        assertNotNull(ipv4Addr);
        assertNotNull(ipv4Prefix);
        assertNotNull(ipv4Other);
        assertTrue(LocalNetworkPermissionHelper.isAddressInPrefix(ipv4Addr, ipv4Prefix, 24));
        assertFalse(LocalNetworkPermissionHelper.isAddressInPrefix(ipv4Other, ipv4Prefix, 24));
        assertFalse(LocalNetworkPermissionHelper.isAddressInPrefix(ipv4Addr, ipv4Prefix, 0));

        assertNull(LocalNetworkPermissionHelper.parseIpLiteralBytes("not.an.ip"));
        assertNull(LocalNetworkPermissionHelper.parseIpLiteralBytes("999.1.1.1"));
        assertNull(LocalNetworkPermissionHelper.parseIpLiteralBytes("fd00:::1"));
    }
}
