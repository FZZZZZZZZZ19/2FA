package app.pulse.totp;

import android.security.keystore.*;
import java.nio.file.*;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;

final class Vault {
    private final Path file;
    private SecretKey key;
    Vault(Path dir){file=dir.resolve("accounts.v1");}
    List<Entry> load() throws Exception {
        String alias="pulse.accounts.v1";
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        key=(SecretKey)store.getKey(alias,null);
        if(Files.notExists(file))return new ArrayList<>();
        if(key==null)throw new IllegalStateException();
        return Entry.decode(Files.readAllBytes(file),key);
    }
    void save(List<Entry> entries) throws Exception {
        if(key==null){
            KeyGenerator generator=KeyGenerator.getInstance("AES","AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder("pulse.accounts.v1",
                    KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build());
            key=generator.generateKey();
        }
        Path temp=file.resolveSibling("accounts.tmp");
        Files.write(temp,Entry.encode(entries,key));
        Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
}
