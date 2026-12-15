package org.kinolite.probe;

import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

/** Public archive search; licenses are uploader declarations, not independent legal verification.
 * Restrict to explicit CC BY, CC BY-SA or CC0; recheck metadata before retrieving a descriptor. */
final class ArchiveTorrentIndex {
    static final int PAGE=24;
    private static final String ROOT="https://archive.org";
    static final class Entry {
        final String id,title,license,language;
        Entry(String id,String title,String license,String language){this.id=id;this.title=title;this.license=license;this.language=language;}
    }
    static final class Page {
        final List<Entry> rows;final boolean more;
        Page(List<Entry> rows,boolean more){this.rows=rows;this.more=more;}
    }
    private ArchiveTorrentIndex(){}
    static boolean idValid(String id){return id!=null&&id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,127}");}
    static boolean allowed(String raw){
        try{
            URI u=new URI(raw);
            if(!"creativecommons.org".equalsIgnoreCase(u.getHost())||u.getRawUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null||
                u.getPort()!=-1||!("https".equals(u.getScheme())||"http".equals(u.getScheme())))return false;
            return u.getPath().matches("/licenses/(by|by-sa)/(1\\.0|2\\.0|2\\.5|3\\.0|4\\.0)/?")||
                u.getPath().matches("/publicdomain/zero/1\\.0/?");
        }catch(Exception e){return false;}
    }
    private static String value(Object raw){
        if(raw instanceof JSONArray){JSONArray a=(JSONArray)raw;return a.length()==1?a.optString(0,""):"";}
        return raw instanceof String?(String)raw:"";
    }
    static Page search(String query,boolean russian,int page)throws Exception{
        if(query==null||query.length()>128||page<1||page>100)throw new IOException("invalid search");
        String q=query.replaceAll("[^\\p{L}\\p{N} _.-]"," ").trim().replaceAll(" +"," ");
        String filter="mediatype:movies AND format:\"Archive BitTorrent\" AND (licenseurl:http*creativecommons.org/licenses/by/* OR licenseurl:http*creativecommons.org/licenses/by-sa/* OR licenseurl:http*creativecommons.org/publicdomain/zero/*)";
        if(russian)filter+=" AND language:(rus OR Russian OR ru)";
        if(!q.isEmpty())filter+=" AND title:\""+q+"\"";
        Uri.Builder u=Uri.parse(ROOT+"/advancedsearch.php").buildUpon()
            .appendQueryParameter("q",filter).appendQueryParameter("output","json")
            .appendQueryParameter("rows",Integer.toString(PAGE)).appendQueryParameter("page",Integer.toString(page))
            .appendQueryParameter("sort[]","downloads desc");
        for(String field:new String[]{"identifier","title","licenseurl","language"})u.appendQueryParameter("fl[]",field);
        JSONObject response=json(u.build().toString()).getJSONObject("response");
        JSONArray docs=response.getJSONArray("docs");ArrayList<Entry> rows=new ArrayList<>();HashSet<String> ids=new HashSet<>();
        for(int i=0;i<Math.min(docs.length(),PAGE);i++){
            JSONObject d=docs.optJSONObject(i);if(d==null)continue;
            String id=d.optString("identifier",""),title=d.optString("title","").trim(),license=value(d.opt("licenseurl"));
            if(!idValid(id)||title.isEmpty()||title.length()>512||!allowed(license)||!ids.add(id))continue;
            rows.add(new Entry(id,title,license,value(d.opt("language"))));
        }
        return new Page(rows,page*PAGE<response.optLong("numFound",0));
    }
    static byte[] descriptor(String id)throws Exception{
        if(!idValid(id))throw new IOException("invalid item");
        JSONObject data=json(ROOT+"/metadata/"+Uri.encode(id));
        JSONObject meta=data.getJSONObject("metadata");
        if(!id.equals(meta.optString("identifier"))||!"movies".equals(meta.optString("mediatype"))||
            !allowed(value(meta.opt("licenseurl")))||truthy(meta.opt("access-restricted-item"))||
            truthy(meta.opt("private"))||truthy(data.opt("is_dark")))throw new IOException("license or access");
        JSONArray files=data.getJSONArray("files");
        if(files.length()>2000)throw new IOException("too many files");
        String name=null;
        for(int i=0;i<files.length();i++){
            JSONObject row=files.optJSONObject(i);if(row==null||truthy(row.opt("private")))continue;
            String candidate=row.optString("name","");
            long size=row.optLong("size",-1);
            if("Archive BitTorrent".equals(row.optString("format"))&&candidate.matches("[A-Za-z0-9._-]{1,200}\\.torrent")&&size>0&&size<=1024*1024){name=candidate;break;}
        }
        if(name==null)throw new IOException("missing torrent");
        return fetch(ROOT+"/download/"+Uri.encode(id)+"/"+Uri.encode(name),1024*1024,true);
    }
    private static boolean truthy(Object raw){return raw!=null&&("true".equalsIgnoreCase(String.valueOf(raw))||"1".equals(String.valueOf(raw))||"yes".equalsIgnoreCase(String.valueOf(raw)));}
    private static JSONObject json(String url)throws Exception{return new JSONObject(new String(fetch(url,2*1024*1024,false),StandardCharsets.UTF_8));}
    private static byte[] fetch(String url,int limit,boolean redirect)throws Exception{
        URI uri=PlaylistInput.sourceUri(url);
        for(int i=0;i<3;i++){
            String host=uri.getHost().toLowerCase(Locale.ROOT);
            if(!host.equals("archive.org")&&!(redirect&&host.endsWith(".archive.org")))throw new IOException("host");
            HttpsURLConnection c=(HttpsURLConnection)uri.toURL().openConnection();
            try{
                c.setInstanceFollowRedirects(false);c.setConnectTimeout(6000);c.setReadTimeout(6000);c.setUseCaches(false);
                c.setRequestProperty("User-Agent","KinoLiteRS/0.7.4 (https://github.com/redkin111-create/Kinolite-rs)");
                c.setRequestProperty("Accept-Encoding","identity");
                int code=c.getResponseCode();
                if(redirect&&(code==301||code==302||code==303||code==307||code==308)){
                    String loc=c.getHeaderField("Location");if(loc==null)throw new IOException("redirect");
                    uri=PlaylistInput.sourceUri(uri.resolve(loc).toString());continue;
                }
                CatalogFailure.checkHttp(code);if(c.getContentLengthLong()>limit)throw new PlaylistInput.TooLarge();
                try(InputStream in=c.getInputStream()){return PlaylistInput.read(in,limit,System.nanoTime()+TimeUnit.SECONDS.toNanos(16));}
            }finally{c.disconnect();}
        }
        throw new IOException("redirect limit");
    }
}
