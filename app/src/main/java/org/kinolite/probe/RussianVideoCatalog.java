package org.kinolite.probe;
import java.util.*;
import java.util.regex.Pattern;

/** Only identified public uploads of the named publishers. No inferred stream URL. */
final class RussianVideoCatalog {
    private static final Pattern ID=Pattern.compile("[0-9a-f]{32}");
    static final class Work {
        final String key,title,publisher,year;
        final boolean series;
        final List<String> videos;
        Work(String key,String title,String publisher,String year,boolean series,String... ids){
            this.key=key;this.title=title;this.publisher=publisher;this.year=year;this.series=series;
            if(ids.length==0||ids.length>100)throw new IllegalArgumentException("episode count");
            for(String id:ids)if(!valid(id))throw new IllegalArgumentException("video id");
            videos=Collections.unmodifiableList(Arrays.asList(ids.clone()));
        }
    }
    private static final List<Work> WORKS=Collections.unmodifiableList(Arrays.asList(
        new Work("ivan","Иван Васильевич меняет профессию","Мосфильм","1973",false,"de108b940b59e5e9d361077328ca9201"),
        new Work("diamond","Бриллиантовая рука","Мосфильм","1968",false,"1a7baf7b3eb80925774b0174b1e2c0f9"),
        new Work("gentlemen","Джентльмены удачи","Мосфильм","1971",false,"8f50ed5a7841ff1418671a3c6b7440d4"),
        new Work("caucasus","Кавказская пленница","Мосфильм","1966",false,"2959f7a99504290930cc68951bd2f5ce"),
        new Work("love","Любовь и голуби","Мосфильм","1984",false,"68781d890618ea50933ec020fd5060bf"),
        new Work("chairs","Двенадцать стульев","Мосфильм","1971",false,"4232221505bec06a96915d745c00885a","c6cf0c4f2993c9a73f1de1eb8afae952"),
        new Work("freud","Метод Фрейда","Star Media","2012",true,
            "0c45bb583018b7fa89f2fdd4fc84c93c","5c2abf8811097e399061f6230672f764","a066992bb6ff97b838df8dd6138e4edc","cbaaf49ddba8709ac57f6797f7692931",
            "3c733e768dc89069832486cb6189aa7d","f65a942279a2c802698553bb44dadb26","7673f9b2e215d8d73ee6098848750aa5","dd8939e95f8a6195f2ac27d850cd6c6e",
            "02f65563629dff441408b8c06bc7262d","0e89c4b62bf9fcb3e6caa3041ad6ae7f","e45c3a4c5b3db9c808e82324885ce970","75cc808333f29b2141062c331476bb18")
    ));
    private RussianVideoCatalog(){}
    static boolean valid(String id){return id!=null&&ID.matcher(id).matches();}
    static Work get(String key){for(Work w:WORKS)if(w.key.equals(key))return w;return null;}
    static List<Work> list(boolean series,String query){
        String q=TrackerLibrary.normalize(MediaCatalogPolicy.query(query));List<Work> out=new ArrayList<>();
        for(Work w:WORKS)if(w.series==series&&TrackerLibrary.normalize(w.title).contains(q))out.add(w);
        return out;
    }
    static String page(String id){if(!valid(id))throw new IllegalArgumentException("video");return "https://rutube.ru/video/"+id+"/";}
    static String embed(String id){if(!valid(id))throw new IllegalArgumentException("video");return "https://rutube.ru/play/embed/"+id+"?skinColor=42d3a0";}
}
