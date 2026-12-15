package org.kinolite.probe;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** AES-GCM protected source in internal storage. No plaintext URL on disk. */
final class PlaylistStore {
    private final String alias;
    private static final int MAGIC=0x4b495031;
    private static final int MAX_ENVELOPE=PlaylistInput.MAX_BYTES+32768;
    private final AtomicFile file;
    static final class Source {
        final String remote,label; final byte[] bytes;
        Source(String remote,byte[] bytes) { this(remote,bytes,""); }
        Source(String remote,byte[] bytes,String label){this.remote=remote;this.bytes=bytes;this.label=label;}
    }
    PlaylistStore(Context context) {
        this(context,"iptv-source.v1","kinolite.iptv.source.v1");
    }
    private PlaylistStore(Context context,String filename,String alias){
        this.alias=alias;file=new AtomicFile(new File(context.getNoBackupFilesDir(),filename));
    }
    static PlaylistStore guide(Context context){return new PlaylistStore(context,"xmltv-source.v1","kinolite.xmltv.source.v1");}
    static PlaylistStore torrent(Context context,String slot){
        if(!SavedTorrentKey.valid(slot))throw new IllegalArgumentException("slot");
        return new PlaylistStore(context,"saved-torrents/"+slot+".bin","kinolite.torrent."+slot);
    }
    private SecretKey key(boolean create) throws GeneralSecurityException,IOException {
        KeyStore keys=KeyStore.getInstance("AndroidKeyStore"); keys.load(null);
        java.security.Key existing=keys.getKey(alias,null);
        if(existing instanceof SecretKey) return (SecretKey)existing;
        if(!create) throw new GeneralSecurityException("missing_key");
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).setKeySize(256).build());
        return gen.generateKey();
    }
    Source load() throws IOException,GeneralSecurityException {
        if(!file.getBaseFile().exists() && !new File(file.getBaseFile().getPath()+".bak").exists()) return null;
        byte[] encoded;
        try(FileInputStream in=file.openRead()) { encoded=PlaylistInput.read(in,MAX_ENVELOPE,0); }
        DataInputStream envelope=new DataInputStream(new ByteArrayInputStream(encoded));
        if(envelope.readInt()!=MAGIC) throw new IOException("version");
        int ivLength=envelope.readUnsignedByte();
        if(ivLength!=12) throw new IOException("nonce");
        byte[] iv=new byte[ivLength]; envelope.readFully(iv);
        byte[] ciphertext=PlaylistInput.read(envelope,MAX_ENVELOPE,0);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,iv));
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(cipher.doFinal(ciphertext)));
        String remote=in.readUTF();
        if(!remote.isEmpty()) PlaylistInput.sourceUri(remote);
        int size=in.readInt();
        if(size<=0||size>PlaylistInput.MAX_BYTES) throw new IOException("size");
        byte[] bytes=new byte[size]; in.readFully(bytes);
        String label="";if(alias.startsWith("kinolite.torrent.")&&in.available()>0){label=in.readUTF();if(label.length()>256)throw new IOException("label");}
        if(in.read()!=-1) throw new IOException("trailing_data");
        return new Source(remote,bytes,label);
    }
    void save(Source source) throws IOException,GeneralSecurityException {
        if(source.bytes.length<=0 || source.bytes.length>PlaylistInput.MAX_BYTES) throw new IOException("size");
        if(!source.remote.isEmpty()) PlaylistInput.sourceUri(source.remote);
        ByteArrayOutputStream raw=new ByteArrayOutputStream(source.bytes.length+256);
        try(DataOutputStream out=new DataOutputStream(raw)) {
            out.writeUTF(source.remote); out.writeInt(source.bytes.length); out.write(source.bytes);
            if(alias.startsWith("kinolite.torrent."))out.writeUTF(SavedTorrentKey.label(source.label));
        }
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key(true));
        byte[] iv=cipher.getIV(), encrypted=cipher.doFinal(raw.toByteArray());
        if(iv.length!=12 || encrypted.length>MAX_ENVELOPE-17) throw new IOException("envelope");
        FileOutputStream out=file.startWrite();
        boolean ok=false;
        try {
            DataOutputStream data=new DataOutputStream(out);
            data.writeInt(MAGIC); data.writeByte(iv.length); data.write(iv); data.write(encrypted); data.flush();
            file.finishWrite(out); ok=true;
        } finally { if(!ok) file.failWrite(out); }
    }
    void clear() throws IOException,GeneralSecurityException {
        // Delete the key first so any residual encrypted file cannot be decrypted.
        KeyStore keys=KeyStore.getInstance("AndroidKeyStore"); keys.load(null);
        if(keys.containsAlias(alias)) keys.deleteEntry(alias);
        file.delete();
    }
}
