package app.pulse.totp;

import java.io.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class Entry {
    final String name, tags, note, secret, password;
    Entry(String name,String tags,String note,String secret){
        this(name,tags,note,secret,"");
    }
    Entry(String name,String tags,String note,String secret,String password){
        this.password=password;
        this.name=name; this.tags=tags; this.note=note; this.secret=secret;
    }
    boolean matches(String query){
        return (name+" "+tags+" "+note).toLowerCase(Locale.ROOT)
                .contains(query.trim().toLowerCase(Locale.ROOT));
    }
    static byte[] encode(List<Entry> entries, SecretKey key) throws Exception {
        ByteArrayOutputStream plain=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(plain);
        out.writeInt(-2); // Version 1.1 started directly with a nonnegative count.
        out.writeInt(entries.size());
        for(Entry e:entries){
            out.writeUTF(e.name);out.writeUTF(e.tags);out.writeUTF(e.note);out.writeUTF(e.secret);out.writeUTF(e.password);
        }
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key);
        ByteArrayOutputStream result=new ByteArrayOutputStream();
        if(cipher.getIV().length!=12)throw new IOException();
        result.write(cipher.getIV());
        result.write(cipher.doFinal(plain.toByteArray()));
        return result.toByteArray();
    }
    static List<Entry> decode(byte[] data, SecretKey key) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,data,0,12));
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(cipher.doFinal(data,12,data.length-12)));
        List<Entry> entries=new ArrayList<>();
        int header=in.readInt();
        int count=header==-2?in.readInt():header;
        for(int i=0;i<count;i++)entries.add(new Entry(in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF(),header==-2?in.readUTF():""));
        if(count<0||in.available()!=0)throw new IOException();
        return entries;
    }
}
