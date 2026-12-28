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
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.netty.channel.nethernet.AddressSource;
import org.cloudburstmc.netty.channel.nethernet.NetherNetChannel;
import org.cloudburstmc.netty.channel.nethernet.SourcedAddress;
import org.cloudburstmc.netty.util.nethernet.IpRangeSet;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

final class PlayerAddresses {
    private static final IpRangeSet MICROSOFT_RELAYS = IpRangeSet.parse(List.of("20.202.0.0/16"));
    private static final IpRangeSet NOT_PUBLIC = IpRangeSet.parse(List.of(
        "0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8", "169.254.0.0/16", "172.16.0.0/12",
        "192.168.0.0/16", "224.0.0.0/4", "240.0.0.0/4",
        "::/128", "::1/128", "fc00::/7", "fe80::/10", "fec0::/10", "ff00::/8"));

    private PlayerAddresses() {
    }

    static boolean isThisMachine(InetAddress address, List<InetSocketAddress> advertised) {
        if (address.isLoopbackAddress() || advertised.stream().anyMatch(entry -> address.equals(entry.getAddress()))) {
            return true;
        }
        try {
            return NetworkInterface.getByInetAddress(address) != null;
        } catch (SocketException e) {
            return false;
        }
    }

    static @Nullable SourcedAddress signaled(@Nullable SourcedAddress source, @Nullable String offer,
                                             Predicate<InetAddress> thisMachine) {
        if (source == null || source.source() != AddressSource.SIGNALING) {
            return source;
        }
        InetAddress from = source.address().getAddress();
        if (from == null || !thisMachine.test(from)) {
            return source;
        }
        InetSocketAddress player = fromOffer(offer);
        return player == null ? source : new SourcedAddress(player, AddressSource.HOST, source.address());
    }

    static @Nullable InetSocketAddress fromOffer(@Nullable String offer) {
        if (offer == null) {
            return null;
        }
        InetSocketAddress reflexive = null;
        InetSocketAddress relayBase = null;
        for (String line : offer.split("[\r\n]+")) {
            String[] fields = line.trim().split("\\s+");
            if (fields.length < 8 || !fields[0].startsWith("a=candidate:") || !fields[6].equals("typ")) {
                continue;
            }
            if (fields[7].equals("srflx")) {
                reflexive = preferred(reflexive, publicEndpoint(fields[4], fields[5]));
            } else if (fields[7].equals("relay") && fields.length >= 12
                && fields[8].equals("raddr") && fields[10].equals("rport")) {
                relayBase = preferred(relayBase, publicEndpoint(fields[9], fields[11]));
            }
        }
        return reflexive != null ? reflexive : relayBase;
    }

    static @Nullable SourcedAddress insteadOfRelay(SourcedAddress signaled, SourcedAddress reported,
                                                   Supplier<NetherNetChannel.@Nullable Path> selectedPath) {
        if (signaled.source() != AddressSource.HOST || !MICROSOFT_RELAYS.contains(reported.address().getAddress())) {
            return null;
        }
        NetherNetChannel.Path path = selectedPath.get();
        if (path != null && path.remote() != null && !"relay".equals(path.remoteType())
            && isPublic(path.remote().getAddress())) {
            return new SourcedAddress(path.remote(), AddressSource.ICE, null);
        }
        return signaled;
    }

    static boolean isPublic(@Nullable InetAddress address) {
        return address != null && !NOT_PUBLIC.contains(address) && !MICROSOFT_RELAYS.contains(address);
    }

    private static @Nullable InetSocketAddress preferred(@Nullable InetSocketAddress current,
                                                         @Nullable InetSocketAddress candidate) {
        if (current == null) {
            return candidate;
        }
        boolean better = candidate != null && current.getAddress() instanceof Inet6Address
            && !(candidate.getAddress() instanceof Inet6Address);
        return better ? candidate : current;
    }

    private static @Nullable InetSocketAddress publicEndpoint(String host, String port) {
        byte[] bytes = host.indexOf('%') < 0 ? NetUtil.createByteArrayFromIpAddressString(host) : null;
        if (bytes == null) {
            return null;
        }
        try {
            InetAddress address = InetAddress.getByAddress(bytes);
            return isPublic(address) ? new InetSocketAddress(address, Integer.parseInt(port)) : null;
        } catch (UnknownHostException | IllegalArgumentException e) {
            return null;
        }
    }
}
