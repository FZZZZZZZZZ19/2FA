package app.pulse.totp;

import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.util.*;

final class Qr {
    static String decode(LuminanceSource image){
        Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
        for(LuminanceSource source:new LuminanceSource[]{image,image.invert()}){
            try{
                return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source)),hints).getText().trim();
            }catch(ReaderException ignored){}
        }
        return null;
    }
    static boolean supported(String text){
        if(text==null||text.length()>4096||!text.regionMatches(true,0,"otpauth://totp/",0,15))return false;
        try{new Totp(text);return true;}catch(Exception ex){return false;}
    }
}
