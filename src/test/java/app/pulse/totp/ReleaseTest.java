package app.pulse.totp;

import java.nio.file.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReleaseTest {
    final String url="https://github.com/FZZZZZZZZZ19/2FA/releases/download/v1.3/Pulse2FA-1.3.apk";
    final String digest="sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    @Test public void ordering(){
        assertTrue(Release.number("1.10")>Release.number("1.9.99"));
        assertEquals(Release.number("1.3"),Release.number("1.3.0"));
        assertThrows(IllegalArgumentException.class,()->Release.number("1.3-beta"));
    }
    @Test public void rejectOtherSources(){
        assertThrows(IllegalArgumentException.class,()->new Release("1.3",url.replace("github.com","example.org"),3,digest));
        assertThrows(IllegalArgumentException.class,()->new Release("1.3",url,3,""));
    }
    @Test public void checkDigest() throws Exception {
        Release r=new Release("1.3",url,3,digest);
        Path p=Files.createTempFile("release-test",".bin");
        try{
            Files.write(p,new byte[]{97,98,99});r.verify(p.toFile());
            Files.write(p,new byte[]{98,98,99});
            assertThrows(SecurityException.class,()->r.verify(p.toFile()));
        }finally{Files.delete(p);}
    }
}
