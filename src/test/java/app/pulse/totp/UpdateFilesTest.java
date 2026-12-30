package app.pulse.totp;

import java.io.*;
import java.nio.file.Files;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class UpdateFilesTest {
    @Rule public TemporaryFolder folder=new TemporaryFolder();
    @Test public void isolatedEvenOnRetry() throws Exception {
        File cache=folder.getRoot();
        File first=UpdateFiles.target(cache,"2.0"),retry=UpdateFiles.target(cache,"2.0");
        File next=UpdateFiles.target(cache,"2.0.1");
        assertNotEquals(first,retry);assertNotEquals(first,next);
        assertNull(UpdateFiles.readable(cache,next.getName()));
        Files.write(first.toPath(),new byte[]{1});Files.write(next.toPath(),new byte[]{2});
        assertEquals(first,UpdateFiles.readable(cache,first.getName()));
        assertArrayEquals(new byte[]{2},Files.readAllBytes(UpdateFiles.readable(cache,next.getName()).toPath()));
        assertNull(UpdateFiles.readable(cache,"../"+first.getName()));
        assertNull(UpdateFiles.readable(cache,"update.apk"));
        assertNull(UpdateFiles.readable(cache,"Pulse2FA.apk"));
        assertNull(UpdateFiles.readable(cache,"export.p2fa"));
    }
    @Test public void cleanupDoesNotRemovePendingOrUserFiles() throws Exception {
        File cache=folder.getRoot();
        File previous=UpdateFiles.target(cache,"1.5.1"),installed=UpdateFiles.target(cache,"2.0");
        File future=UpdateFiles.target(cache,"2.0.1");
        File legacy=folder.newFile("update.apk"),backup=folder.newFile("export.p2fa");
        File data=folder.newFile("accounts.v1"),partial=folder.newFile("release-123.apk");
        assertTrue(previous.createNewFile());assertTrue(installed.createNewFile());assertTrue(future.createNewFile());
        UpdateFiles.cleanup(cache,"2.0");
        assertFalse(legacy.exists());assertFalse(previous.exists());assertFalse(installed.exists());
        assertTrue(future.exists());assertTrue(backup.exists());assertTrue(data.exists());assertTrue(partial.exists());
    }
}
