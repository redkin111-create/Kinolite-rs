package org.kinolite.probe;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Hash the exact bencoded info dictionary, not mutable tracker/announce fields. */
final class TorrentIdentity {
    private TorrentIdentity(){}
    static String infoHash(byte[] data){
        if(data==null||data.length<8||data.length>1024*1024)return null;
        try{
            Scanner s=new Scanner(data);s.expect('d');int start=-1,end=-1;
            while(s.peek()!='e'){
                int k=s.string();boolean info=s.at-k==4&&data[k]=='i'&&data[k+1]=='n'&&data[k+2]=='f'&&data[k+3]=='o';
                int value=s.at;
                if(info&&(start>=0||s.peek()!='d'))return null;
                s.skip(1);
                if(info){start=value;end=s.at;}
            }
            s.expect('e');if(s.at!=data.length||start<0)return null;
            MessageDigest d=MessageDigest.getInstance("SHA-1");d.update(data,start,end-start);
            StringBuilder hex=new StringBuilder(40);for(byte b:d.digest()){hex.append(Character.forDigit((b&255)>>>4,16));hex.append(Character.forDigit(b&15,16));}
            return hex.toString();
        }catch(IllegalArgumentException|IndexOutOfBoundsException e){return null;}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static final class Scanner {
        final byte[] b;int at,nodes;
        Scanner(byte[] b){this.b=b;}
        int peek(){if(at>=b.length)throw bad();return b[at]&255;}
        void expect(int c){if(peek()!=c)throw bad();at++;}
        IllegalArgumentException bad(){return new IllegalArgumentException("bencode");}
        int string(){
            int n=0,digits=0;boolean zero=peek()=='0';
            while(peek()!=':'){int c=peek();if(c<'0'||c>'9'||++digits>7||(zero&&digits>1))throw bad();n=n*10+c-'0';if(n>b.length)throw bad();at++;}
            if(digits==0)throw bad();at++;int start=at;if(n>b.length-at)throw bad();at+=n;return start;
        }
        void skip(int depth){
            if(depth>32||++nodes>100000)throw bad();int c=peek();
            if(c=='i'){at++;boolean neg=peek()=='-';if(neg)at++;int start=at;boolean zero=peek()=='0';while(peek()!='e'){int d=peek();if(d<'0'||d>'9'||at-start>=20)throw bad();at++;}if(at==start||(zero&&(neg||at-start>1)))throw bad();at++;}
            else if(c=='l'||c=='d'){at++;while(peek()!='e'){if(c=='d')string();skip(depth+1);}at++;}
            else string();
        }
    }
}
