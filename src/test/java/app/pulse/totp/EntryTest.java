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

    @Test public void combinedFilterAndOrdering(){
        Entry other=new Entry("Other","工作室","","");
        Entry favorite=new Entry("常用","工作，个人、工作　校园","测试","","pwd",true);
        List<Entry> all=Arrays.asList(other,sample,favorite);
        assertEquals(Arrays.asList(favorite,sample,other),Entry.visible(all,"",""));
        assertEquals(Arrays.asList(favorite,sample),Entry.visible(all,"","工作"));
        assertEquals(Collections.singletonList(sample),Entry.visible(all,"EXAM","工作"));
        assertEquals(3,favorite.tagSet().size());
        assertEquals(Arrays.asList(sample,other),Entry.visible(Arrays.asList(other,sample),"",""));
    }
    @Test public void upgradeFrom13AndPin() throws Exception {
        SecretKey key=KeyGenerator.getInstance("AES").generateKey();
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        java.io.DataOutputStream out=new java.io.DataOutputStream(bytes);
        out.writeInt(-2);out.writeInt(2);
        for(Entry e:Arrays.asList(sample,new Entry("第二条","","",""))){
            out.writeUTF(e.name);out.writeUTF(e.tags);out.writeUTF(e.note);
            out.writeUTF(e.secret);out.writeUTF(" 密码! ");
        }
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key);
        byte[] data=c.doFinal(bytes.toByteArray());
        bytes.reset();bytes.write(c.getIV());bytes.write(data);
        List<Entry> items=Entry.decode(bytes.toByteArray(),key);
        assertFalse(items.get(0).pinned);
        items.set(0,items.get(0).togglePin());
        List<Entry> saved=Entry.decode(Entry.encode(items,key),key);
        Entry e=saved.get(0);
        assertTrue(e.pinned);assertFalse(e.togglePin().pinned);
        assertEquals(sample.name,e.name);assertEquals(sample.tags,e.tags);assertEquals(sample.note,e.note);
        assertEquals(sample.secret,e.secret);assertEquals(" 密码! ",e.password);
        assertEquals("第二条",saved.get(1).name);assertFalse(saved.get(1).pinned);
    }
}
