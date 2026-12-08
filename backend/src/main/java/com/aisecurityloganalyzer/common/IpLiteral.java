package com.aisecurityloganalyzer.common;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Pattern;

public final class IpLiteral {

    private static final Pattern ADDRESS = Pattern.compile("[0-9A-Fa-f:.]{2,45}");
    private static final Pattern IPV4 = Pattern.compile("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}");

    private IpLiteral() {
    }

    public static boolean isValid(String address) {
        if (!ADDRESS.matcher(address).matches()) {
            return false;
        }
        int colon = address.lastIndexOf(':');
        if (colon >= 0) {
            if (address.indexOf('.') >= 0 && !isIpv4(address.substring(colon + 1))) {
                return false;
            }
            try {
                new URI("http://[" + address + "]/");
                return true;
            } catch (URISyntaxException exception) {
                return false;
            }
        }
        return isIpv4(address);
    }

    private static boolean isIpv4(String address) {
        if (!IPV4.matcher(address).matches()) {
            return false;
        }
        for (String part : address.split("\\.")) {
            if (Integer.parseInt(part) > 255 || (part.length() > 1 && part.startsWith("0"))) {
                return false;
            }
        }
        return true;
    }
}
