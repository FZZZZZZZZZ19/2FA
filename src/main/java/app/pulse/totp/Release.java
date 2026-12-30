package app.pulse.totp;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

final class Release {
    static final String REPO="FZZZZZZZZZ19/2FA";
    static final String API="https://api.github.com/repos/"+REPO+"/releases/latest";
    static final String PAGE="https://github.com/"+REPO+"/releases/latest";
    static final String MANIFEST=PAGE+"/download/update.json";
    static String metadata() throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try{fetch(API,bytes,1048576);}
        catch(IOException offline){
            bytes.reset();
            fetch(MANIFEST,bytes,65536);
        }
        return bytes.toString("UTF-8");
    }
    final String version,url,digest;
    final long size;
    static long number(String version){
        if(!version.matches("[0-9]{1,6}([.][0-9]{1,6}){1,2}"))throw new IllegalArgumentException();
        String[] parts=version.split("[.]");
        return Long.parseLong(parts[0])*1000000000000L+Long.parseLong(parts[1])*1000000L+
                (parts.length==3?Long.parseLong(parts[2]):0);
    }
    Release(String version,String url,long size,String digest){
        number(version);
        if(!url.equals("https://github.com/"+REPO+"/releases/download/v"+version+"/Pulse2FA-"+version+".apk")
                ||size<1||size>67108864||!digest.matches("sha256:[a-f0-9]{64}"))throw new IllegalArgumentException();
        this.version=version;this.url=url;this.size=size;this.digest=digest;
    }
    static void fetch(String url,OutputStream out,long limit) throws IOException {
        for(int hop=0;hop<5;hop++){
            URL target=new URL(url);
            String host=target.getHost();
            if(!"https".equals(target.getProtocol())||target.getUserInfo()!=null||
                    !(host.equals("api.github.com")||host.equals("github.com")||
                    host.equals("release-assets.githubusercontent.com")||host.equals("objects.githubusercontent.com")))
                throw new IOException();
            HttpsURLConnection c=(HttpsURLConnection)target.openConnection();
            try{
                c.setInstanceFollowRedirects(false);c.setUseCaches(false);
                c.setRequestProperty("User-Agent","Pulse2FA-Android");
                c.setRequestProperty("Accept-Encoding","identity");
                c.setConnectTimeout(12000);c.setReadTimeout(25000);
                int status=c.getResponseCode();
                if(status>=300&&status<400){url=new URL(target,c.getHeaderField("Location")).toString();continue;}
                if(status!=200)throw new IOException("HTTP "+status);
                try(InputStream in=c.getInputStream()){
                    byte[] buf=new byte[16384];int n;
                    while((n=in.read(buf))!=-1){
                        if((limit-=n)<0)throw new IOException();
                        out.write(buf,0,n);
                    }
                }
                return;
            }finally{c.disconnect();}
        }
        throw new IOException();
    }
    void verify(File apk) throws Exception {
        if(apk.length()!=size)throw new SecurityException();
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(apk)){
            byte[] buf=new byte[16384];int n;
            while((n=in.read(buf))!=-1)md.update(buf,0,n);
        }
        StringBuilder actual=new StringBuilder("sha256:");
        for(byte b:md.digest())actual.append(String.format(Locale.ROOT,"%02x",b&255));
        if(!digest.contentEquals(actual))throw new SecurityException();
    }
}
