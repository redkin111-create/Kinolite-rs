package org.kinolite.probe;
import android.net.Uri;
/** Exact media URLs from Commons file pages, with attribution. Not a network availability claim. */
final class StarterMedia {
    private StarterMedia(){}
    private static final String[][] ROWS={
        {"open:bbb","Big Buck Bunny alt.webm","https://upload.wikimedia.org/wikipedia/commons/8/88/Big_Buck_Bunny_alt.webm","Blender Foundation / bigbuckbunny.org","by/3.0"},
        {"open:spring","Spring - Blender Open Movie.webm","https://upload.wikimedia.org/wikipedia/commons/transcoded/a/a5/Spring_-_Blender_Open_Movie.webm/Spring_-_Blender_Open_Movie.webm.480p.vp9.webm?download=","Blender Foundation / Blender Studio","by/4.0"},
        {"open:elephants","Elephants Dream (2006).webm","https://upload.wikimedia.org/wikipedia/commons/transcoded/a/a2/Elephants_Dream_%282006%29.webm/Elephants_Dream_%282006%29.webm.480p.vp9.webm?download=","Blender Foundation / Netherlands Media Art Institute / elephantsdream.org","by/2.5"},
        {"open:steel","Tears of Steel 1080p.webm","https://upload.wikimedia.org/wikipedia/commons/transcoded/c/cb/Tears_of_Steel_1080p.webm/Tears_of_Steel_1080p.webm.480p.vp9.webm?download=","Blender Foundation / mango.blender.org","by/3.0"},
        {"open:caminandes:1","Caminandes- Llama Drama - Short Movie.ogv","https://upload.wikimedia.org/wikipedia/commons/transcoded/d/d0/Caminandes-_Llama_Drama_-_Short_Movie.ogv/Caminandes-_Llama_Drama_-_Short_Movie.ogv.480p.vp9.webm?download=","Pablo Vazquez, Beorn Leonard, Francesco Siddi; Jan Morgenstern","by/3.0"},
        {"open:caminandes:2","Caminandes - Gran Dillama - Blender Foundation's new Open Movie.webm","https://upload.wikimedia.org/wikipedia/commons/transcoded/7/7c/Caminandes_-_Gran_Dillama_-_Blender_Foundation%27s_new_Open_Movie.webm/Caminandes_-_Gran_Dillama_-_Blender_Foundation%27s_new_Open_Movie.webm.480p.vp9.webm?download=","caminandes.com / Blender Institute","by-sa/3.0"},
        {"open:caminandes:3","Caminandes 3 - Llamigos - Blender Animated Short.webm","https://upload.wikimedia.org/wikipedia/commons/transcoded/a/ab/Caminandes_3_-_Llamigos_-_Blender_Animated_Short.webm/Caminandes_3_-_Llamigos_-_Blender_Animated_Short.webm.480p.vp9.webm?download=","Blender / Caminandes 3: Llamigos","by/3.0"}
    };
    static OpenCinema.Source resolve(String id,String file){
        for(String[] r:ROWS)if(r[0].equals(id)&&r[1].equals(file)){
            String license=r[4].replace("by-sa/","CC BY-SA ").replace("by/","CC BY ");
            return new OpenCinema.Source(r[2],r[3]+" • версия Wikimedia Commons, без изменений приложением",license,"https://creativecommons.org/licenses/"+r[4]+"/","https://commons.wikimedia.org/wiki/File:"+Uri.encode(r[1]));
        }
        return null;
    }
}
