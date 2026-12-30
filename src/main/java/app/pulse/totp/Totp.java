package app.pulse.totp;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class Totp {
    private final Mac mac;
    final int period, digits;
    final String algorithm;

    Totp(String input) throws Exception {
        String key = input.trim();
        Map<String,String> params = new HashMap<>();
        if (key.contains(":")) {
            URI uri = new URI(key);
            if (!"otpauth".equalsIgnoreCase(uri.getScheme()) ||
                !"totp".equalsIgnoreCase(uri.getAuthority()) || uri.getRawQuery()==null)
                throw new IllegalArgumentException();
            for (String pair : uri.getRawQuery().split("&")) {
                String[] parts = pair.split("=",2);
                if (parts.length!=2 || params.put(URLDecoder.decode(parts[0],"UTF-8"),
                    URLDecoder.decode(parts[1],"UTF-8"))!=null) throw new IllegalArgumentException();
            }
            key = params.getOrDefault("secret","");
        }
        digits = Integer.parseInt(params.getOrDefault("digits","6"));
        period = Integer.parseInt(params.getOrDefault("period","30"));
        algorithm = params.getOrDefault("algorithm","SHA1").toUpperCase(Locale.ROOT);
        if ((digits!=6 && digits!=8) || period<1 || period>86400 ||
            !algorithm.matches("SHA(1|256|512)")) throw new IllegalArgumentException();
        key = key.replaceAll("[\\s-]","").toUpperCase(Locale.ROOT);
        if (!key.matches("[A-Z2-7]+={0,6}")) throw new IllegalArgumentException();
        String raw = key.replace("=","");
        int n = raw.length();
        if (n<8 || "136".contains(""+(n%8)) || (n!=key.length() && key.length()%8!=0))
            throw new IllegalArgumentException();
        byte[] bytes = new byte[n*5/8];
        int acc=0, bits=0, pos=0;
        for (char c : raw.toCharArray()) {
            acc = (acc<<5) | "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".indexOf(c);
            bits+=5;
            if (bits>=8) bytes[pos++]=(byte)(acc >>> (bits-=8));
        }
        if ((acc & ((1<<bits)-1))!=0) throw new IllegalArgumentException();
        mac = Mac.getInstance("Hmac"+algorithm);
        mac.init(new SecretKeySpec(bytes,mac.getAlgorithm()));
        Arrays.fill(bytes,(byte)0);
    }

    String code(long seconds) {
        byte[] h = mac.doFinal(ByteBuffer.allocate(8).putLong(seconds/period).array());
        int value = ByteBuffer.wrap(h).getInt(h[h.length-1]&15) & 0x7fffffff;
        return String.format(Locale.ROOT,"%0"+digits+"d",value%(digits==6?1000000:100000000));
    }
}
