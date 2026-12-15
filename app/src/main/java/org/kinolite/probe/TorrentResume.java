package org.kinolite.probe;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** History keys contain only a digest of the exact descriptor and a file index. */
final class TorrentResume {
    private TorrentResume(){}
    static String identity(byte[] descriptor){
        if(descriptor==null||descriptor.length==0||descriptor.length>1024*1024)return null;
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(descriptor);
            StringBuilder out=new StringBuilder(64);
            for(byte b:digest){out.append(Character.forDigit((b&255)>>>4,16));out.append(Character.forDigit(b&15,16));}
            return out.toString();
        }catch(NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable",e);}
    }
    static String fileKey(int index){return index<0?null:Integer.toString(index);}
    static boolean shouldSave(boolean rendered,boolean ended){return rendered||ended;}
}
