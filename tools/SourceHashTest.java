package org.kinolite.probe;
import java.nio.charset.StandardCharsets;
public final class SourceHashTest {
    public static void main(String[] args){
        if(!"ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad".equals(SourceHash.identity("abc".getBytes(StandardCharsets.UTF_8))))throw new AssertionError("digest");
        if(SourceHash.identity(new byte[0])!=null||SourceHash.identity(null)!=null||SourceHash.identity(new byte[1024*1024+1])!=null)throw new AssertionError("bounds");
        System.out.println("SourceHashTest: digest and bounds PASS");
    }
}
