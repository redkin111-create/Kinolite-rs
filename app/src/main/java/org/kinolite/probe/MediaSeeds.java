package org.kinolite.probe;
import java.util.*;
/** Small original bilingual title index, not a streaming catalogue or provider ranking. */
final class MediaSeeds {
    private MediaSeeds(){}
    private static final String[][] MOVIES={
        {"tt0816692","Интерстеллар","Interstellar","2014","Sci-Fi, Adventure, Drama"},
        {"tt1375666","Начало","Inception","2010","Sci-Fi, Action, Thriller"},
        {"tt0133093","Матрица","The Matrix","1999","Sci-Fi, Action"},
        {"tt0468569","Тёмный рыцарь","The Dark Knight","2008","Action, Crime, Drama"},
        {"tt1160419","Дюна","Dune","2021","Sci-Fi, Adventure, Drama"},
        {"tt15239678","Дюна: Часть вторая","Dune: Part Two","2024","Sci-Fi, Action, Adventure"},
        {"tt15398776","Оппенгеймер","Oppenheimer","2023","Biography, Drama, History"},
        {"tt1517268","Барби","Barbie","2023","Comedy, Adventure, Fantasy"},
        {"tt6751668","Паразиты","Parasite","2019","Drama, Thriller"},
        {"tt1853728","Джанго освобождённый","Django Unchained","2012","Drama, Western"},
        {"tt0111161","Побег из Шоушенка","The Shawshank Redemption","1994","Drama"},
        {"tt0109830","Форрест Гамп","Forrest Gump","1994","Drama, Romance"},
        {"tt0120338","Титаник","Titanic","1997","Drama, Romance"},
        {"tt0499549","Аватар","Avatar","2009","Action, Adventure, Sci-Fi"},
        {"tt1630029","Аватар: Путь воды","Avatar: The Way of Water","2022","Action, Adventure, Sci-Fi"},
        {"tt0848228","Мстители","The Avengers","2012","Action, Adventure, Sci-Fi"},
        {"tt4154796","Мстители: Финал","Avengers: Endgame","2019","Action, Adventure, Sci-Fi"},
        {"tt4154756","Мстители: Война бесконечности","Avengers: Infinity War","2018","Action, Adventure, Sci-Fi"},
        {"tt10872600","Человек-паук: Нет пути домой","Spider-Man: No Way Home","2021","Action, Adventure, Fantasy"},
        {"tt1745960","Топ Ган: Мэверик","Top Gun: Maverick","2022","Action, Drama"},
        {"tt0114709","История игрушек","Toy Story","1995","Animation, Adventure, Comedy, Family"},
        {"tt2096673","Головоломка","Inside Out","2015","Animation, Adventure, Comedy, Family"},
        {"tt22022452","Головоломка 2","Inside Out 2","2024","Animation, Adventure, Comedy, Family"},
        {"tt2948356","Зверополис","Zootopia","2016","Animation, Adventure, Comedy, Family"},
        {"tt4633694","Человек-паук: Через вселенные","Spider-Man: Into the Spider-Verse","2018","Animation, Action, Adventure"},
        {"tt0245429","Унесённые призраками","Spirited Away","2001","Animation, Adventure, Family"},
        {"tt0088763","Назад в будущее","Back to the Future","1985","Adventure, Comedy, Sci-Fi"},
        {"tt0099785","Один дома","Home Alone","1990","Comedy, Family"},
        {"tt0108052","Список Шиндлера","Schindler's List","1993","Biography, Drama, History"},
        {"tt0110912","Криминальное чтиво","Pulp Fiction","1994","Crime, Drama"}
    };
    private static final String[][] SERIES={
        {"tt0903747","Во все тяжкие","Breaking Bad","2008","Crime, Drama, Thriller"},
        {"tt0944947","Игра престолов","Game of Thrones","2011","Action, Adventure, Drama, Fantasy"},
        {"tt4574334","Очень странные дела","Stranger Things","2016","Drama, Fantasy, Horror"},
        {"tt5180504","Ведьмак","The Witcher","2019","Action, Adventure, Drama, Fantasy"},
        {"tt1190634","Пацаны","The Boys","2019","Action, Comedy, Crime"},
        {"tt11126994","Аркейн","Arcane","2021","Animation, Action, Adventure"},
        {"tt13991232","Одни из нас","The Last of Us","2023","Action, Adventure, Drama"},
        {"tt14392248","Разделение","Severance","2022","Drama, Mystery, Sci-Fi"},
        {"tt11280740","Укрытие","Silo","2023","Drama, Mystery, Sci-Fi"},
        {"tt3032476","Лучше звоните Солу","Better Call Saul","2015","Crime, Drama"},
        {"tt1475582","Шерлок","Sherlock","2010","Crime, Drama, Mystery"},
        {"tt0108778","Друзья","Friends","1994","Comedy, Romance"},
        {"tt0386676","Офис","The Office","2005","Comedy"},
        {"tt0898266","Теория большого взрыва","The Big Bang Theory","2007","Comedy, Romance"},
        {"tt0460681","Сверхъестественное","Supernatural","2005","Drama, Fantasy, Horror"},
        {"tt0411008","Остаться в живых","Lost","2004","Adventure, Drama, Mystery"},
        {"tt0412142","Доктор Хаус","House M.D.","2004","Drama, Mystery"},
        {"tt2442560","Острые козырьки","Peaky Blinders","2013","Crime, Drama"},
        {"tt7366338","Чернобыль","Chernobyl","2019","Drama, History"},
        {"tt2085059","Чёрное зеркало","Black Mirror","2011","Drama, Mystery, Sci-Fi"},
        {"tt7660850","Наследники","Succession","2018","Drama"},
        {"tt14452776","Медведь","The Bear","2022","Comedy, Drama"},
        {"tt13443470","Уэнсдэй","Wednesday","2022","Comedy, Crime, Fantasy"},
        {"tt10234724","Лунный рыцарь","Moon Knight","2022","Action, Adventure, Fantasy"},
        {"tt8111088","Мандалорец","The Mandalorian","2019","Action, Adventure, Sci-Fi"},
        {"tt1748166","Первопроходец","Pioneer One","2010","Drama, Sci-Fi"}
    };
    static List<MediaCatalogPolicy.Entry> list(boolean series){
        List<MediaCatalogPolicy.Entry> out=new ArrayList<>();
        for(String[] r:series?SERIES:MOVIES)out.add(new MediaCatalogPolicy.Entry(r[0],series,r[1],r[2],r[3],"",MediaCatalogPolicy.poster(r[0]),r[4],""));
        return out;
    }
    static MediaCatalogPolicy.Entry local(boolean series,String id){for(MediaCatalogPolicy.Entry e:list(series))if(e.id.equals(id))return e;return null;}
}
