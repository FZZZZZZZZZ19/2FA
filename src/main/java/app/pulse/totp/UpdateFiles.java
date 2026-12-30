package app.pulse.totp;

import java.io.*;
import java.nio.file.*;
import java.util.UUID;
import java.util.regex.*;

final class UpdateFiles {
    private static final Pattern NAME=Pattern.compile(
        "Pulse2FA-([0-9]{1,6}(?:\\.[0-9]{1,6}){1,2})-[0-9a-f]{32}\\.apk");
    static File target(File cache,String version){
        Release.number(version);
        return new File(cache,"Pulse2FA-"+version+"-"+UUID.randomUUID().toString().replace("-","")+".apk");
    }
    static File readable(File cache,String name){
        if(name==null||!NAME.matcher(name).matches())return null;
        File file=new File(cache,name);
        return Files.isRegularFile(file.toPath(),LinkOption.NOFOLLOW_LINKS)?file:null;
    }
    static void cleanup(File cache,String installed){
        File[] files=cache.listFiles();
        if(files==null)return;
        long stale=System.currentTimeMillis()-24*60*60*1000L;
        for(File file:files){
            String name=file.getName();
            Matcher match=NAME.matcher(name);
            boolean expired=file.lastModified()<stale;
            if(name.equals("update.apk")||
                (match.matches()&&(Release.number(match.group(1))<=Release.number(installed)||expired))||
                (expired&&name.matches("release-[0-9]+\\.apk"))){
                if(file.isFile())file.delete();
            }
        }
    }
}
