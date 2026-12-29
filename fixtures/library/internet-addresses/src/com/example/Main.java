package com.example;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

/** Addresses from their texts and bytes. It asks nobody else for a name. */
public class Main {
    private static final String[] PARTS = {"0", "1", "10", "255", "256", "010", "0x1f", "ffff", "fe80", "FF02", "abcd", "12345", ".", ".", ".", ":", ":", ":", "::", "::", "%", "%lo0", "%1", "%99", "%nix", "[", "]", "g", "-1", "+1", " "};

    private static long seed = 4;

    private static int next(int bound) {
        seed = seed * 0x5DEECE66DL + 11 & (1L << 48) - 1;
        return (int) ((seed >>> 20) % bound);
    }

    private static void show(InetAddress address) {
        System.out.println("  " + address + " " + Arrays.toString(address.getAddress()) + " " + address.hashCode() + " " + address.getClass().getSimpleName());
        System.out.println("  " + address.isAnyLocalAddress() + address.isLoopbackAddress() + address.isLinkLocalAddress() + address.isSiteLocalAddress() + address.isMulticastAddress()
                + address.isMCGlobal() + address.isMCLinkLocal() + address.isMCNodeLocal() + address.isMCOrgLocal() + address.isMCSiteLocal());
        if (address instanceof Inet6Address six) System.out.println("  " + six.getScopeId() + " " + six.isIPv4CompatibleAddress() + " " + six.getHostAddress());
    }

    /** Whether nobody has to be asked for it: every one is a number or has a bracket. */
    private static boolean isNumber(String text) {
        if (text.isEmpty() || text.startsWith("[")) return true;
        if (Character.digit(text.charAt(0), 16) < 0 && text.charAt(0) != ':') return false;
        return text.indexOf(':') >= 0;
    }

    private static void find(String text) {
        System.out.println("[" + text + "]");
        try {
            show(InetAddress.getByName(text));
        } catch (UnknownHostException e) {
            System.out.println("  " + e + " / " + e.getCause());
        }
    }

    private static void bytes() throws Exception {
        for (byte[] bytes : new byte[][] {{}, {1, 2, 3, 4}, {-1, 0, 127, -128}, {1, 2, 3}, new byte[16], {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, -1, -1, 1, 2, 3, 4}, {-2, -128, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1}, new byte[17], null}) {
            System.out.println(Arrays.toString(bytes));
            try {
                show(InetAddress.getByAddress(bytes));
                show(InetAddress.getByAddress("name", bytes));
                show(InetAddress.getByAddress("[::]", bytes));
                show(InetAddress.getByAddress("", bytes));
            } catch (UnknownHostException e) {
                System.out.println("  " + e);
            }
            for (int scope : new int[] {-3, 0, 1, 7}) {
                try {
                    show(Inet6Address.getByAddress("six", bytes, scope));
                } catch (UnknownHostException e) {
                    System.out.println("  " + e);
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        for (String text : new String[] {"127.0.0.1", "1.2.3", "1.2", "1", "0", "4294967295", "1.2.3.4", "010.1.1.1", "255.255.255.255", "224.0.0.1", "239.255.0.1", "10.0.0.1", "172.16.0.1", "172.32.0.1",
                "192.168.1.1", "169.254.3.4", "0.0.0.0", "::", "::1", "[::1]", "[1.2.3.4]", "::1.2.3.4", "::ffff:1.2.3.4", "1::2::3", "1:2:3:4:5:6:7:8", "1:2:3:4:5:6:7", "1:2:3:4:5:6:7:8:9", "1:2:3:4:5:6:1.2.3.4",
                "ff02::1", "ff05::2", "fec0::1", "fe80::1%lo0", "fe80::1%1", "fe80::1%99", "fe80::1%nix", "::%", "::1%", "[", "[]", "[::1", "::g", "00001::", "::ffff:1.2.3.4%1", ":", ":::", ":1:2", "1:2:"}) find(text);
        int tried = 0;
        while (tried < 1500) {
            StringBuilder text = new StringBuilder();
            for (int n = next(9) + 1; n > 0; n--) text.append(PARTS[next(PARTS.length)]);
            if (!isNumber(text.toString())) continue;
            tried++;
            find(text.toString());
        }
        bytes();
        System.out.println(Arrays.toString(InetAddress.getAllByName("127.0.0.1")) + " " + Arrays.toString(InetAddress.getAllByName("::1")) + Arrays.toString(InetAddress.getAllByName(null)));
        System.out.println(InetAddress.getLoopbackAddress() + " " + InetAddress.getByName("localhost") + " " + InetAddress.getByName(null) + " " + InetAddress.getByName(""));
        InetAddress one = InetAddress.getByAddress("a", new byte[] {1, 2, 3, 4});
        System.out.println(one.equals(InetAddress.getByName("1.2.3.4")) + " " + one.equals(null) + " " + one.getHostName() + " " + one.getHostAddress() + " " + (one instanceof Inet4Address));
        System.out.println(InetAddress.getByName("::1").equals(InetAddress.getByName("::1")) + " " + InetAddress.getByName("::1").equals(InetAddress.getByName("::2")));
        System.out.println(InetAddress.getLocalHost().getHostName().isEmpty());
    }
}
