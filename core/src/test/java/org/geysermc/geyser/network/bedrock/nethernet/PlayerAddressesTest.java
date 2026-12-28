/*
 * Copyright (c) 2026 GeyserMC. http://geysermc.org
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 *
 * @author GeyserMC
 * @link https://github.com/GeyserMC/Geyser
 */

package org.geysermc.geyser.network.bedrock.nethernet;

import io.netty.util.NetUtil;
import org.cloudburstmc.netty.channel.nethernet.AddressSource;
import org.cloudburstmc.netty.channel.nethernet.NetherNetChannel;
import org.cloudburstmc.netty.channel.nethernet.SourcedAddress;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerAddressesTest {
    private static final String HOST = "a=candidate:1 1 udp 2130706431 192.168.1.20 50000 typ host\r\n";
    private static final String SRFLX = "a=candidate:2 1 udp 1694498815 203.0.113.7 50001 typ srflx raddr 192.168.1.20 rport 50000\r\n";
    private static final String RELAY = "a=candidate:3 1 udp 16777215 20.202.1.2 3478 typ relay raddr 198.51.100.9 rport 50002\r\n";

    @Test
    void reflexiveCandidateWins() {
        assertEquals(endpoint("203.0.113.7", 50001), PlayerAddresses.fromOffer("v=0\r\n" + HOST + RELAY + SRFLX));
    }

    @Test
    void publicRelayBaseWithoutReflexiveCandidate() {
        assertEquals(endpoint("198.51.100.9", 50002), PlayerAddresses.fromOffer(HOST + RELAY));
    }

    @Test
    void wildcardRelayBase() {
        assertNull(PlayerAddresses.fromOffer(HOST + RELAY.replace("198.51.100.9", "0.0.0.0")));
    }

    @Test
    void onlyUnusableCandidates() {
        StringBuilder offer = new StringBuilder(HOST);
        for (String address : List.of("10.0.0.1", "172.16.0.1", "192.168.0.1", "127.0.0.1", "169.254.1.1", "100.64.0.1",
            "100.127.255.254", "224.0.0.1", "0.0.0.0", "255.255.255.255", "20.202.9.9", "::", "::1", "fe80::1", "fd00::1",
            "ff02::1", "::ffff:10.0.0.1", "host.example.com", "abcd.local")) {
            offer.append(SRFLX.replace("203.0.113.7", address));
        }
        assertNull(PlayerAddresses.fromOffer(offer.toString()));
    }

    @Test
    void ipv6() {
        String ipv6 = SRFLX.replace("203.0.113.7", "2001:db8::7");
        assertEquals(endpoint("2001:db8::7", 50001), PlayerAddresses.fromOffer(HOST + ipv6));
        assertEquals(endpoint("203.0.113.7", 50001), PlayerAddresses.fromOffer(ipv6 + SRFLX));
        assertEquals(endpoint("203.0.113.7", 50001), PlayerAddresses.fromOffer(SRFLX + ipv6));
    }

    @Test
    void malformedLines() {
        assertNull(PlayerAddresses.fromOffer(null));
        assertNull(PlayerAddresses.fromOffer(""));
        assertNull(PlayerAddresses.fromOffer("""
            a=candidate:
            a=candidate:1 1 udp 1 203.0.113.7 50001 typ
            a=candidate:1 1 udp 1 203.0.113.7 port typ srflx
            a=candidate:1 1 udp 1 203.0.113.7 70000 typ srflx
            a=candidate:1 1 udp 1 203.0.113.7 -1 typ srflx
            a=candidate:1 1 udp 1 999.0.113.7 50001 typ srflx
            a=candidate:1 1 udp 1 fe80::1%eth0 50001 typ srflx
            a=candidate:1 1 udp 1 20.202.1.2 3478 typ relay raddr 198.51.100.9
            garbage typ srflx
            """));
        assertEquals(endpoint("203.0.113.7", 50001), PlayerAddresses.fromOffer("a=candidate:\n\n" + SRFLX));
    }

    @Test
    void offerFromThisMachine() {
        SourcedAddress loopback = source("127.0.0.1", AddressSource.SIGNALING);
        SourcedAddress signaled = PlayerAddresses.signaled(loopback, SRFLX,
            address -> PlayerAddresses.isThisMachine(address, List.of()));
        assertEquals(new SourcedAddress(endpoint("203.0.113.7", 50001), AddressSource.HOST, loopback.address()), signaled);
        assertSame(loopback, PlayerAddresses.signaled(loopback, HOST, address -> true));
    }

    @Test
    void offerFromElsewhere() {
        SourcedAddress remote = source("198.51.100.50", AddressSource.SIGNALING);
        assertSame(remote, PlayerAddresses.signaled(remote, SRFLX,
            address -> PlayerAddresses.isThisMachine(address, List.of())));
        SourcedAddress proxied = source("127.0.0.1", AddressSource.SIGNALING_PROXY_PROTOCOL);
        assertSame(proxied, PlayerAddresses.signaled(proxied, SRFLX, address -> true));
        assertNull(PlayerAddresses.signaled(null, SRFLX, address -> true));
    }

    @Test
    void thisMachine() {
        List<InetSocketAddress> advertised = List.of(endpoint("198.51.100.1", 0),
            InetSocketAddress.createUnresolved("play.example.com", 19132));
        assertTrue(PlayerAddresses.isThisMachine(address("127.0.0.1"), List.of()));
        assertTrue(PlayerAddresses.isThisMachine(address("::1"), List.of()));
        assertTrue(PlayerAddresses.isThisMachine(address("198.51.100.1"), advertised));
        assertFalse(PlayerAddresses.isThisMachine(address("198.51.100.2"), advertised));
    }

    @Test
    void relayReportedForRelayedOffer() {
        SourcedAddress player = source("203.0.113.7", AddressSource.HOST);
        SourcedAddress relay = source("20.202.1.2", AddressSource.ICE);
        assertSame(player, PlayerAddresses.insteadOfRelay(player, relay, () -> null));
        assertSame(player, PlayerAddresses.insteadOfRelay(player, relay, () -> path("20.202.1.2", "prflx")));
        assertSame(player, PlayerAddresses.insteadOfRelay(player, relay, () -> path("198.51.100.9", "relay")));
        assertSame(player, PlayerAddresses.insteadOfRelay(player, relay, () -> path("192.168.1.20", "host")));
    }

    @Test
    void selectedPathMovedToDirect() {
        SourcedAddress player = source("203.0.113.7", AddressSource.HOST);
        SourcedAddress relay = source("20.202.1.2", AddressSource.TURN);
        assertEquals(new SourcedAddress(endpoint("198.51.100.9", 50002), AddressSource.ICE, null),
            PlayerAddresses.insteadOfRelay(player, relay, () -> path("198.51.100.9", "srflx")));
    }

    @Test
    void directAddressesAreKept() {
        SourcedAddress player = source("203.0.113.7", AddressSource.HOST);
        assertNull(PlayerAddresses.insteadOfRelay(player, source("198.51.100.9", AddressSource.ICE), () -> null));
        assertNull(PlayerAddresses.insteadOfRelay(source("203.0.113.7", AddressSource.SIGNALING),
            source("20.202.1.2", AddressSource.ICE), () -> null));
    }

    private static NetherNetChannel.Path path(String remote, String type) {
        return new NetherNetChannel.Path(endpoint("192.168.1.2", 19132), "host", endpoint(remote, 50002), type);
    }

    private static SourcedAddress source(String address, AddressSource source) {
        return new SourcedAddress(endpoint(address, 40000), source, null);
    }

    private static InetSocketAddress endpoint(String address, int port) {
        return new InetSocketAddress(address(address), port);
    }

    private static InetAddress address(String address) {
        try {
            return InetAddress.getByAddress(NetUtil.createByteArrayFromIpAddressString(address));
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException(e);
        }
    }
}
