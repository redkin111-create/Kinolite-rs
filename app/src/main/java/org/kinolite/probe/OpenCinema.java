package org.kinolite.probe;

import android.net.Uri;
import android.text.Html;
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

/** Small client of documented public WikiFlix and Wikimedia APIs. No embedded WebView,
 * account or external player; resolve an openly licensed Commons video only on selection. */
final class OpenCinema {
    private static final String WIKI="https://wikiflix.toolforge.org/api.php";
    private static final String COMMONS="https://commons.wikimedia.org/w/api.php";
    static final int PAGE=24;
    static final class Entry {
        final String id,title,description,poster,file;
        final int year;
        Entry(String id,String title,int year,String description,String poster,String file){
            this.id=id;this.title=title;this.year=year;this.description=description;this.poster=poster;this.file=file;
        }
    }
    static final class Page{
        final List<Entry> rows;final boolean more;
        Page(List<Entry> rows,boolean more){this.rows=rows;this.more=more;}
    }
    static final class Source {
        final String url,credit,license,licenseUrl,page;
        Source(String url,String credit,String license,String licenseUrl,String page){
            this.url=url;this.credit=credit;this.license=license;this.licenseUrl=licenseUrl;this.page=page;
        }
    }
    private OpenCinema(){}
    static List<Entry> starters(){
        ArrayList<Entry> list=new ArrayList<>();
        list.add(new Entry("open:bbb","Большой Бак Банни",2008,"Анимационная короткометражка Blender Foundation. Без необходимости русской озвучки.","https://upload.wikimedia.org/wikipedia/commons/thumb/8/88/Big_Buck_Bunny_alt.webm/320px--Big_Buck_Bunny_alt.webm.jpg","Big Buck Bunny alt.webm"));
        list.add(new Entry("open:spring","Весна",2019,"Короткометражная анимация о пастушке и её собаке.","https://upload.wikimedia.org/wikipedia/commons/thumb/a/a5/Spring_-_Blender_Open_Movie.webm/330px--Spring_-_Blender_Open_Movie.webm.jpg","Spring - Blender Open Movie.webm"));
        list.add(new Entry("open:elephants","Мечта слонов",2006,"Фантастическая анимационная короткометражка.","https://upload.wikimedia.org/wikipedia/commons/thumb/a/a2/Elephants_Dream_%282006%29.webm/330px--Elephants_Dream_%282006%29.webm.jpg","Elephants Dream (2006).webm"));
        list.add(new Entry("open:steel","Слёзы стали",2012,"Научно-фантастический короткометражный фильм.","https://upload.wikimedia.org/wikipedia/commons/thumb/c/cb/Tears_of_Steel_1080p.webm/330px--Tears_of_Steel_1080p.webm.jpg","Tears of Steel 1080p.webm"));
        return list;
    }
    static List<Entry> series(){
        ArrayList<Entry> list=new ArrayList<>();
        list.add(new Entry("open:caminandes","Каминандес (Caminandes)",2013,"Открытый анимационный мини-сериал о ламе Коро. Без диалогов.","https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/Caminandes_3_-_Llamigos_-_Blender_Animated_Short.webm/330px--Caminandes_3_-_Llamigos_-_Blender_Animated_Short.webm.jpg",null));
        return list;
    }
    static List<Entry> episodes(String id){
        ArrayList<Entry> list=new ArrayList<>();
        if("open:caminandes".equals(id)){
            list.add(new Entry("open:caminandes:1","Сезон 1 • Серия 1 — Llama Drama",2013,"",null,"Caminandes- Llama Drama - Short Movie.ogv"));
            list.add(new Entry("open:caminandes:2","Сезон 1 • Серия 2 — Gran Dillama",2013,"",null,"Caminandes - Gran Dillama - Blender Foundation's new Open Movie.webm"));
            list.add(new Entry("open:caminandes:3","Сезон 1 • Серия 3 — Llamigos",2016,"","https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/Caminandes_3_-_Llamigos_-_Blender_Animated_Short.webm/330px--Caminandes_3_-_Llamigos_-_Blender_Animated_Short.webm.jpg","Caminandes 3 - Llamigos - Blender Animated Short.webm"));
        }
        return list;
    }
    static Page films(String query,int offset)throws Exception{
        if(offset<0||offset>10000||query.length()>128)throw new IOException("invalid_request");
        boolean search=!query.trim().isEmpty();
        Uri.Builder uri=Uri.parse(WIKI).buildUpon().appendQueryParameter("language","ru");
        if(search)uri.appendQueryParameter("action","search").appendQueryParameter("query",query.trim());
        else uri.appendQueryParameter("action","get_special").appendQueryParameter("key","highly_ranked")
            .appendQueryParameter("offset",Integer.toString(offset)).appendQueryParameter("limit",Integer.toString(PAGE));
        JSONObject root=json(uri.build().toString());
        if(!"OK".equals(root.optString("status")))throw new IOException("catalog_status");
        JSONObject data=root.getJSONObject("data");JSONArray entries=data.getJSONArray("entries");
        ArrayList<Entry> rows=new ArrayList<>();HashSet<String> ids=new HashSet<>();
        int first=search?Math.min(offset,entries.length()):0;
        int end=Math.min(entries.length(),first+PAGE);
        for(int i=first;i<end;i++){
            JSONObject row=entries.optJSONObject(i);if(row==null)continue;
            String q=row.optString("q","").replaceFirst("^Q","");
            String title=row.optString("label","").trim();
            if(!q.matches("[1-9][0-9]{0,15}")||title.isEmpty()||title.length()>512||!ids.add(q))continue;
            String image=row.optString("image","");
            rows.add(new Entry("Q"+q,title,row.optInt("year",0),"WikiFlix • язык видео уточняется",thumb(image),null));
        }
        boolean more=search?end<entries.length():offset+PAGE<data.optInt("total",0);
        return new Page(rows,more);
    }
    static Source resolve(Entry entry)throws Exception{
        Source pinned=StarterMedia.resolve(entry.id,entry.file);if(pinned!=null)return pinned;
        String file=entry.file;
        if(file==null){
            if(!entry.id.matches("Q[1-9][0-9]{0,15}"))throw new IOException("unknown_work");
            JSONObject root=json(Uri.parse(WIKI).buildUpon().appendQueryParameter("action","get_entry")
                .appendQueryParameter("q",entry.id.substring(1)).appendQueryParameter("language","ru").build().toString());
            if(!"OK".equals(root.optString("status")))throw new IOException("catalog_status");
            JSONObject data=root.optJSONObject("data");JSONArray files=data==null?null:data.optJSONArray("entry_files");
            if(files!=null)for(int i=0;i<Math.min(files.length(),64);i++){
                JSONObject row=files.optJSONObject(i);if(row==null||row.optInt("property")!=10)continue;
                String trailer=row.optString("is_trailer","0");if(!"0".equals(trailer)&&!"false".equalsIgnoreCase(trailer)&&!trailer.isEmpty())continue;
                String key=row.optString("key","");
                if(validFile(key)){file=key;break;}
            }
        }
        if(!validFile(file))throw new IOException("no_commons_source");
        String base=Uri.parse(COMMONS).buildUpon().appendQueryParameter("action","query")
            .appendQueryParameter("format","json").appendQueryParameter("formatversion","2")
            .appendQueryParameter("titles","File:"+file).appendQueryParameter("prop","imageinfo|videoinfo")
            .appendQueryParameter("iiprop","url|mime|extmetadata|size")
            .appendQueryParameter("iiextmetadatafilter","LicenseShortName|LicenseUrl|Artist|Credit|Restrictions")
            .appendQueryParameter("viprop","derivatives").build().toString();
        JSONArray pages=json(base).getJSONObject("query").getJSONArray("pages");
        JSONObject page=pages.getJSONObject(0);
        JSONObject info=page.getJSONArray("imageinfo").getJSONObject(0);
        JSONObject ext=info.getJSONObject("extmetadata");
        String license=value(ext,"LicenseShortName"),licenseUrl=value(ext,"LicenseUrl");
        String normalized=license.toLowerCase(Locale.ROOT);
        // Prefer explicit open licensing. For PD, Commons' assessment is not universal.
        boolean open=normalized.matches("cc by(-sa)? [1-4]\\.[05]")||normalized.startsWith("cc0")||normalized.equals("public domain")||normalized.equals("pdm");
        if(!open||!value(ext,"Restrictions").trim().isEmpty())throw new IOException("license_not_confirmed");
        String credit=plain(value(ext,"Artist"));if(credit.isEmpty())credit=plain(value(ext,"Credit"));
        if(credit.isEmpty())credit="Автор указан на странице файла";
        if(credit.length()>900)credit=credit.substring(0,900);
        String media=info.optString("url","");
        String mime=info.optString("mime","");
        // Prefer a supported <=720p transcode where present. Never manufacture a transcode URL.
        int best=0;String chosen=null;
        JSONArray vi=page.optJSONArray("videoinfo");
        JSONObject v=vi==null||vi.length()==0?null:vi.optJSONObject(0);
        JSONArray derivatives=v==null?null:v.optJSONArray("derivatives");
        if(derivatives!=null)for(int i=0;i<Math.min(derivatives.length(),64);i++){
            JSONObject d=derivatives.optJSONObject(i);if(d==null)continue;
            String src=d.optString("src",""),type=d.optString("type","");
            int height=d.optInt("height",0);
            if(height>0&&height<=720&&mediaUrl(src)&&(type.startsWith("video/webm")||type.startsWith("video/mp4"))){
                int score=height+(type.startsWith("video/mp4")?1000:0);
                if(score>best){best=score;chosen=src;}
            }
        }
        if(chosen==null&&mediaUrl(media)&&(mime.equals("video/webm")||mime.equals("video/mp4"))
            &&info.optInt("height",9999)<=1080)chosen=media;
        if(chosen==null)throw new IOException("no_compatible_video");
        return new Source(chosen,credit,license,licenseUrl,"https://commons.wikimedia.org/wiki/File:"+Uri.encode(file));
    }
    private static boolean validFile(String name){
        return name!=null&&!name.isEmpty()&&name.length()<=512&&!name.contains("/")&&!name.contains("\\")&&!name.contains("|")
            &&!name.chars().anyMatch(Character::isISOControl)&&name.toLowerCase(Locale.ROOT).matches(".*\\.(webm|mp4|ogv)");
    }
    private static boolean mediaUrl(String raw){
        try{return "upload.wikimedia.org".equals(PlaylistInput.sourceUri(raw).getHost())&&raw.length()<4096;}
        catch(IllegalArgumentException e){return false;}
    }
    private static String thumb(String file){
        if(file==null||file.isEmpty()||file.length()>512||file.contains("/")||file.contains("\\")||file.contains("|"))return null;
        return "https://commons.wikimedia.org/wiki/Special:FilePath/"+Uri.encode(file)+"?width=240";
    }
    private static String value(JSONObject j,String key){JSONObject o=j.optJSONObject(key);return o==null?"":o.optString("value","");}
    private static String plain(String s){return Html.fromHtml(s,Html.FROM_HTML_MODE_LEGACY).toString().trim();}
    private static JSONObject json(String raw)throws Exception{
        URI uri=PlaylistInput.sourceUri(raw);
        if(!"wikiflix.toolforge.org".equals(uri.getHost())&&!"commons.wikimedia.org".equals(uri.getHost()))throw new IOException("host");
        HttpsURLConnection c=(HttpsURLConnection)uri.toURL().openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(6000);c.setReadTimeout(6000);
            c.setRequestProperty("User-Agent","KinoLiteRS/0.7.3 (https://github.com/redkin111-create/Kinolite-rs)");
            c.setRequestProperty("Accept","application/json");
            CatalogFailure.checkHttp(c.getResponseCode());if(c.getContentLengthLong()>1024*1024)throw new PlaylistInput.TooLarge();
            try(InputStream in=c.getInputStream()){
                return new JSONObject(new String(PlaylistInput.read(in,1024*1024,System.nanoTime()+TimeUnit.SECONDS.toNanos(16)),StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }
}
