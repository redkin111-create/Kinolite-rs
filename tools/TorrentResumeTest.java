package org.kinolite.probe;

import java.nio.charset.StandardCharsets;

public final class TorrentResumeTest {
    private static int n;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
    public static void main(String[] args){
        byte[] a="descriptor A".getBytes(StandardCharsets.UTF_8);
        byte[] b="descriptor B".getBytes(StandardCharsets.UTF_8);
        String id=TorrentResume.identity(a);
        check(id!=null&&id.matches("[0-9a-f]{64}"),"digest shape");
        check(id.equals(TorrentResume.identity(a.clone())),"stable identity");
        check(!id.equals(TorrentResume.identity(b)),"distinct descriptors");
        check(TorrentResume.identity(null)==null&&TorrentResume.identity(new byte[0])==null,"reject missing data");
        check(TorrentResume.identity(new byte[1024*1024+1])==null,"size limit");
        check(TorrentResume.fileKey(0).equals("0")&&TorrentResume.fileKey(17).equals("17"),"distinct file keys");
        check(TorrentResume.fileKey(-1)==null,"invalid file index");
        check(!TorrentResume.shouldSave(false,false),"failed start preserves history");
        check(TorrentResume.shouldSave(true,false),"rendered video may save");
        check(TorrentResume.shouldSave(false,true),"ended clears history");
        System.out.println("TorrentResumeTest "+n+"/"+n+" PASS");
    }
}
