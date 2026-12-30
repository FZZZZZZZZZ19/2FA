package app.pulse.totp;
import java.util.*;
import java.security.GeneralSecurityException;
import javax.crypto.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class EntryTest {
    Entry sample=new Entry("Example","工作,测试","第一行\n第二行","JBSWY3DPEHPK3PXP");
    @Test public void search(){
        assertTrue(sample.matches("example")); assertTrue(sample.matches("工作"));
        assertTrue(sample.matches("第二行")); assertFalse(sample.matches("JBSWY"));
    }
    @Test public void roundTrip() throws Exception {
        SecretKey key=KeyGenerator.getInstance("AES").generateKey();
        List<Entry> list=Arrays.asList(sample,new Entry("无密钥","","",""));
        byte[] raw=Entry.encode(list,key);
        assertFalse(Arrays.equals(raw,Entry.encode(list,key)));
        List<Entry> decoded=Entry.decode(raw,key);
        assertEquals(2,decoded.size());assertEquals(sample.tags,decoded.get(0).tags);
        assertEquals(sample.secret,decoded.get(0).secret);assertEquals(sample.note,decoded.get(0).note);
        assertEquals("",decoded.get(1).secret);
        assertTrue(Entry.decode(Entry.encode(Collections.emptyList(),key),key).isEmpty());
        raw[15]^=1;
        assertThrows(GeneralSecurityException.class,()->Entry.decode(raw,key));
    }

    @Test public void upgradeFrom11() throws Exception {
        SecretKey key=KeyGenerator.getInstance("AES").generateKey();
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        java.io.DataOutputStream out=new java.io.DataOutputStream(bytes);
        out.writeInt(2);
        for(Entry e:Arrays.asList(sample,new Entry("只记录","","信息",""))){
            out.writeUTF(e.name);out.writeUTF(e.tags);out.writeUTF(e.note);out.writeUTF(e.secret);
        }
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key);
        byte[] ciphertext=c.doFinal(bytes.toByteArray());
        bytes.reset();bytes.write(c.getIV());bytes.write(ciphertext);
        List<Entry> old=Entry.decode(bytes.toByteArray(),key);
        assertEquals(2,old.size());assertEquals("只记录",old.get(1).name);
        Entry e=old.get(0);assertEquals("",e.password);assertEquals(sample.secret,e.secret);
        String password=" 特殊$字符🪐 ";
        old.set(0,new Entry(e.name,e.tags,e.note,e.secret,password));
        Entry saved=Entry.decode(Entry.encode(old,key),key).get(0);
        assertEquals(password,saved.password);assertFalse(saved.matches("特殊"));
        assertEquals(sample.note,saved.note);assertEquals(sample.tags,saved.tags);
        assertEquals(sample.name,saved.name);assertEquals(sample.secret,saved.secret);
    }
}
