package app.pulse.totp;

import java.io.*;
import java.net.URI;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

final class Transfer {
    static final int LIMIT=32*1024*1024;
    private static final int MAGIC=0x50324601;
    private static final SecureRandom RNG=new SecureRandom();

    private static SecretKey derive(char[] password,byte[] salt) throws Exception {
        PBEKeySpec spec=new PBEKeySpec(password,salt,600000,256);
        try{
            byte[] raw=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            try{return new SecretKeySpec(raw,"AES");}finally{Arrays.fill(raw,(byte)0);}
        }finally{spec.clearPassword();}
    }
    static byte[] backup(List<Entry> list,char[] password) throws Exception {
        if(password.length<10)throw new IllegalArgumentException();
        byte[] salt=new byte[16];RNG.nextBytes(salt);
        byte[] data=Entry.encode(list,derive(password,salt));
        if(data.length>LIMIT-20)throw new IOException();
        return ByteBuffer.allocate(20+data.length).putInt(MAGIC).put(salt).put(data).array();
    }
    static List<Entry> restore(byte[] data,char[] password) throws Exception {
        if(data.length<52||data.length>LIMIT||ByteBuffer.wrap(data).getInt()!=MAGIC)throw new IOException();
        return Entry.decode(Arrays.copyOfRange(data,20,data.length),
            derive(password,Arrays.copyOfRange(data,4,20)));
    }
    static byte[] read(InputStream input,int limit) throws IOException {
        if(input==null)throw new IOException();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[16384];
        int n;
        while((n=input.read(buffer))!=-1){
            if((limit-=n)<0)throw new IOException();
            out.write(buffer,0,n);
        }
        return out.toByteArray();
    }
    static final String[] GROUPS={"abcdefghijkmnopqrstuvwxyz","ABCDEFGHJKLMNPQRSTUVWXYZ","23456789","!@#$%&*+-_=?."};
    static String generate(int length,int mask){
        if(length<8||length>64||mask<1||mask>15)throw new IllegalArgumentException();
        StringBuilder pool=new StringBuilder();
        char[] result=new char[length];
        int pos=0;
        for(int i=0;i<4;i++)if((mask&(1<<i))!=0){
            String chars=GROUPS[i];pool.append(chars);
            result[pos++]=chars.charAt(RNG.nextInt(chars.length()));
        }
        while(pos<length)result[pos++]=pool.charAt(RNG.nextInt(pool.length()));
        for(int i=length-1;i>0;i--){
            int j=RNG.nextInt(i+1);char c=result[j];result[j]=result[i];result[i]=c;
        }
        return new String(result);
    }
    static String label(String uri){
        try{
            URI u=new URI(uri);
            if(!"otpauth".equalsIgnoreCase(u.getScheme())||!"totp".equalsIgnoreCase(u.getAuthority()))return "";
            String name=u.getPath().replaceFirst("^/+","").trim();
            if(name.length()>256||name.matches("(?s).*\\p{Cntrl}.*"))return "";
            return name;
        }catch(Exception ex){return "";}
    }
    static Entry parse(String line) throws Exception {
        if(line.trim().regionMatches(true,0,"otpauth://",0,10)){
            String link=line.trim();String name=label(link);
            if(name.isEmpty()||link.length()>4096)throw new IllegalArgumentException();
            new Totp(link);return new Entry(name,"","",link);
        }
        String sep=line.contains("\t")?"\t":line.contains("----")?"----":"\\|";
        String[] fields=line.split(sep,-1);
        if(fields.length<2||fields.length>5)throw new IllegalArgumentException();
        String name=fields[0].trim(),password=fields[1];
        String key=fields.length>=3?fields[2].trim():"";
        String tags=fields.length>=4?fields[3].trim():"";
        String note=fields.length>=5?fields[4].trim():"";
        if(name.isEmpty()||name.length()>256||password.length()>4096||key.length()>4096||
           tags.length()>512||note.length()>8000)throw new IllegalArgumentException();
        if(!key.isEmpty())new Totp(key);
        return new Entry(name,tags,note,key,password);
    }
    static final class Plan {
        final List<Entry> add=new ArrayList<>();
        final List<Integer> errors=new ArrayList<>();
        final Set<List<String>> known=new HashSet<>();
        final Set<String> names=new HashSet<>();
        int duplicates,conflicts;
        Plan(List<Entry> existing){
            for(Entry e:existing){known.add(fields(e));names.add(e.name);}
        }
        private List<String> fields(Entry e){return Arrays.asList(e.name,e.password,e.secret,e.tags,e.note);}
        void accept(Entry e){
            if(!known.add(fields(e))){duplicates++;return;}
            if(!names.add(e.name))conflicts++;
            add.add(e);
        }
        void parseLines(String input){
            String[] lines=input.replaceFirst("^\uFEFF","").split("\\r\\n?|\\n",2002);
            if(lines.length>2001||(lines.length==2001&&!lines[2000].isEmpty()))throw new IllegalArgumentException();
            for(int i=0;i<lines.length;i++){
                if(lines[i].trim().isEmpty())continue;
                try{accept(parse(lines[i]));}catch(Exception ex){errors.add(i+1);}
            }
        }
    }
}
