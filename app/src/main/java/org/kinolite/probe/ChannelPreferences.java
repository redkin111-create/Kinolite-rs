package org.kinolite.probe;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
/** Local channel preferences contain stable hashes only, no stream addresses. */
final class ChannelPreferences {
    private ChannelPreferences(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("channel_preferences_v1",Context.MODE_PRIVATE);}
    static Set<String> favorites(Context c){return ChannelPins.sanitize(prefs(c).getStringSet("favorites",Collections.emptySet()));}
    static boolean toggle(Context c,String key){
        if(!ChannelPins.valid(key))return false;
        Set<String> keys=favorites(c);
        if(!keys.remove(key)){if(keys.size()>=ChannelPins.LIMIT)return false;keys.add(key);}
        prefs(c).edit().putStringSet("favorites",new HashSet<>(keys)).apply();return true;
    }
    static String last(Context c){String key=prefs(c).getString("last","");return ChannelPins.valid(key)?key:"";}
    static void remember(Context c,String key){if(ChannelPins.valid(key))prefs(c).edit().putString("last",key).apply();}
}
