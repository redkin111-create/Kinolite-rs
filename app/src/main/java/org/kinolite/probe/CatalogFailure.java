package org.kinolite.probe;
import java.io.*;
import java.net.*;
import javax.net.ssl.SSLException;
/** Only bounded categories in UI, never raw exception text or URLs. */
final class CatalogFailure {
    private CatalogFailure(){}
    static final class Http extends IOException {final int code;Http(int code){this.code=code;}}
    static void checkHttp(int code)throws IOException{if(code!=200)throw new Http(code);}
    static String describe(Throwable error){
        for(Throwable e=error;e!=null;e=e.getCause()){
            if(e instanceof Http){int c=((Http)e).code;
                if(c>=300&&c<400)return "переадресация HTTP "+c;
                if(c==401||c==403)return "доступ HTTP "+c;
                if(c==429)return "лимит запросов HTTP 429";
                return "HTTP "+c;}
            if(e instanceof UnknownHostException)return "DNS: адрес не найден";
            if(e instanceof SocketTimeoutException)return "тайм-аут";
            if(e instanceof SSLException)return "ошибка TLS";
            if(e instanceof PlaylistInput.TooLarge)return "ответ слишком большой";
            if(e instanceof ConnectException)return "нет соединения";
            if(e instanceof InterruptedIOException)return "чтение отменено или просрочено";
        }
        return "ошибка ответа или формата";
    }
}
