package org.kinolite.probe;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Preserve existing encrypted guide cache names without any VOD dependency. */
final class SourceHash {
    private SourceHash(){}
    static String identity(byte[] value){
        if(value==null||value.length==0||value.length>1024*1024)return null;
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(value);
            StringBuilder out=new StringBuilder(64);
            for(byte b:digest){out.append(Character.forDigit((b&255)>>>4,16));out.append(Character.forDigit(b&15,16));}
            return out.toString();
        }catch(NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable",e);}
    }
}
