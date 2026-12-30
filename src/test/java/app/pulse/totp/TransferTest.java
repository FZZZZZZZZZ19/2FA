package app.pulse.totp;

import com.google.zxing.*;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.common.BitMatrix;
import java.io.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TransferTest {
    private static final String KEY="JBSWY3DPEHPK3PXP";
    private static final String LINK="otpauth://totp/Work%3Aalice%40example.org?secret="+KEY+"&digits=8&period=60";
    @Test public void backupRoundTripAndIntegrity() throws Exception {
        Entry item=new Entry("账号","工作","换行\n备注",LINK," 密码🪐 ",true);
        char[] password="一个足够长的备份密码123".toCharArray();
        byte[] first=Transfer.backup(Collections.singletonList(item),password);
        byte[] second=Transfer.backup(Collections.singletonList(item),password);
        assertFalse(Arrays.equals(first,second));
        List<Entry> list=Transfer.restore(first,password);
        assertEquals(1,list.size());Entry saved=list.get(0);
        assertEquals(item.name,saved.name);assertEquals(item.password,saved.password);
        assertEquals(item.tags,saved.tags);assertEquals(item.secret,saved.secret);
        assertEquals(item.note,saved.note);assertTrue(saved.pinned);
        assertThrows(Exception.class,()->Transfer.restore(first,"wrong-password".toCharArray()));
        first[first.length-1]^=1;
        assertThrows(Exception.class,()->Transfer.restore(first,password));
        assertThrows(Exception.class,()->Transfer.restore(new byte[2],password));
        assertThrows(Exception.class,()->Transfer.backup(list,"short".toCharArray()));
    }
    @Test public void mergeAndReportErrors(){
        List<Entry> old=Collections.singletonList(new Entry("A","标签","备注",KEY," abc ",true));
        Transfer.Plan plan=new Transfer.Plan(old);
        plan.parseLines("\uFEFFA| abc |"+KEY+"|标签|备注\r\nA----new----"+KEY+"\nBad|x|123\nB\tp|q\t\twork\n"+LINK+"\n"+LINK);
        assertEquals(3,plan.add.size());assertEquals(1,plan.conflicts);
        assertEquals(2,plan.duplicates);assertEquals(Collections.singletonList(3),plan.errors);
        assertEquals("new",plan.add.get(0).password);assertEquals("p|q",plan.add.get(1).password);
        assertEquals("Work:alice@example.org",plan.add.get(2).name);assertEquals(" abc ",old.get(0).password);
    }
    @Test public void passwordCombinations(){
        for(int mask=1;mask<=15;mask++)for(int length:new int[]{8,20,64}){
            String value=Transfer.generate(length,mask);
            assertEquals(length,value.length());
            int used=0;
            for(char c:value.toCharArray())for(int i=0;i<4;i++)if(Transfer.GROUPS[i].indexOf(c)>=0)used|=1<<i;
            assertEquals(mask,used);
        }
        assertThrows(IllegalArgumentException.class,()->Transfer.generate(12,0));
    }
    @Test public void decodeImageAndCameraFrame() throws Exception {
        int width=400;
        BitMatrix matrix=new QRCodeWriter().encode(LINK,BarcodeFormat.QR_CODE,width,width);
        int[] pixels=new int[width*width];byte[] frame=new byte[pixels.length];
        for(int y=0;y<width;y++)for(int x=0;x<width;x++){
            int i=y*width+x;
            pixels[i]=matrix.get(x,y)?0xff000000:0xffffffff;
            frame[x*width+width-1-y]=(byte)pixels[i];
        }
        assertEquals(LINK,Qr.decode(new RGBLuminanceSource(width,width,pixels)));
        assertEquals(LINK,Qr.decode(new PlanarYUVLuminanceSource(frame,width,width,0,0,width,width,false)));
        assertTrue(Qr.supported(LINK));assertFalse(Qr.supported("https://example.org"));
        assertFalse(Qr.supported("otpauth://totp/example?secret=123"));
    }
    @Test public void limitFiles() throws Exception {
        byte[] sample={0,1,2};
        assertArrayEquals(sample,Transfer.read(new ByteArrayInputStream(sample),3));
        assertThrows(IOException.class,()->Transfer.read(new ByteArrayInputStream(sample),2));
    }
}
