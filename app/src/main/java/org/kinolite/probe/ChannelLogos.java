package org.kinolite.probe;
import android.content.Context;
import android.widget.ImageView;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Static tvg-id to artwork mapping; imported stream URLs are never used as image URLs. */
final class ChannelLogos {
    private static Map<String,String> logos;
    private ChannelLogos(){}
    private static synchronized Map<String,String> get(Context c){
        if(logos==null){
            logos=new HashMap<>();
            try(InputStream in=c.getAssets().open("channel-logos.tsv")){
                String raw=new String(PlaylistInput.read(in,128*1024,0),StandardCharsets.UTF_8);
                for(String row:raw.split("\n")){
                    String[] pair=row.split("\t",2);
                    if(pair.length!=2||pair[0].length()>256)continue;
                    try{PlaylistInput.sourceUri(pair[1]);logos.put(pair[0],pair[1]);}catch(IllegalArgumentException ignored){}
                }
            }catch(Exception ignored){}
        }
        return logos;
    }
    static void bind(Context c,ImageView view,String channelId){
        String tvg=NativeCore.guideId(channelId);
        ArtworkLoader.bind(view,tvg==null?null:get(c).get(tvg));
    }
}
