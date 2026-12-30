package app.pulse.totp;
import org.junit.Test;
import static org.junit.Assert.*;

public class TotpTest {
    static final String KEY="GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
    @Test public void vectors() throws Exception {
        String[] keys={KEY,KEY+"GEZDGNBVGY3TQOJQGEZA",KEY+KEY+KEY+"GEZDGNA"};
        String[] alg={"SHA1","SHA256","SHA512"};
        long[] times={59,1111111109,1111111111,1234567890,2000000000,20000000000L};
        String[][] expected={
            {"94287082","07081804","14050471","89005924","69279037","65353130"},
            {"46119246","68084774","67062674","91819424","90698825","77737706"},
            {"90693936","25091201","99943326","93441116","38618901","47863826"}};
        for(int i=0;i<3;i++){
            Totp t=new Totp("otpauth://totp/example?secret="+keys[i]+"&algorithm="+alg[i]+"&digits=8");
            for(int j=0;j<6;j++)assertEquals(expected[i][j],t.code(times[j]));
        }
    }
    @Test public void defaultAndPeriod() throws Exception {
        Totp t=new Totp("gezd gnbv-"+KEY.substring(8));
        assertEquals("287082",t.code(59));assertNotEquals(t.code(59),t.code(60));
        assertEquals("287082",new Totp("otpauth://totp/x?secret="+KEY+"&period=60").code(119));
    }
    @Test public void invalid() {
        for(String s:new String[]{"","123456","otpauth://hotp/x?secret="+KEY,"otpauth://totp/x?secret="+KEY+"&period=0"})
            assertThrows(Exception.class,()->new Totp(s));
    }
}
