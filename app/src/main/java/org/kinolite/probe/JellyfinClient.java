package org.kinolite.probe;

import java.io.*;
import java.net.URI;
import java.net.HttpURLConnection;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CodingErrorAction;
import java.util.*;
import org.json.*;

/** Blocking client for a user-selected HTTPS Jellyfin server. Call only from an explicit worker.
 * Passwords/tokens never persisted, logged, or put in URLs. No redirects, retries or background polling.
 * Catalogue phase only; no playback negotiation, stream discovery or external sources.
 */
final class JellyfinClient {
    private JellyfinClient(){}
    static final class HttpError extends IOException {
        final int code;
        HttpError(int code){super("Jellyfin HTTP "+code);this.code=code;}
    }
    static final class Item {
        final String id,title,type;
        final int season,number;
        Item(String id,String title,String type,int season,int number){
            this.id=id;this.title=title;this.type=type;this.season=season;this.number=number;
        }
    }
    static final class Page {
        final List<Item> items;
        final int next;
        Page(List<Item> items,int next){this.items=Collections.unmodifiableList(items);this.next=next;}
    }
    static final class Session {
        private final JellyfinProtocol api;
        private final String user;
        private String token;
        private Session(JellyfinProtocol api,String user,String token){this.api=api;this.user=user;this.token=token;}
        private String header()throws IOException {
            if(token==null)throw new IOException("sign in required");
            return api.authorization(token);
        }
        Page catalogue(String type,String search,int start)throws IOException {
            return parsePage(request(api.catalog(user,type,search,start),"GET",header(),null),type,start);
        }
        Page episodes(String series,int start)throws IOException {
            return parsePage(request(api.episodes(user,series,start),"GET",header(),null),"Episode",start);
        }
        void logout()throws IOException {
            String auth=header();
            token=null;
            request(api.logout(),"POST",auth,null);
        }
        void forget(){token=null;}
    }
    static Session login(String base,String device,String username,String password)throws IOException {
        if(username==null||username.trim().isEmpty()||username.length()>128||password==null||password.length()>512)
            throw new IOException("invalid credentials");
        JellyfinProtocol api=new JellyfinProtocol(base,device);
        try {
            JSONObject body=new JSONObject().put("Username",username).put("Pw",password);
            JSONObject response=request(api.login(),"POST",api.authorization(null),body);
            String token=response.getString("AccessToken");
            api.authorization(token); // validate before retaining
            String id=JellyfinProtocol.id(response.getJSONObject("User").getString("Id"));
            return new Session(api,id,token);
        }catch(JSONException e){throw new IOException("invalid authentication response");}
    }
    private static Page parsePage(JSONObject response,String type,int start)throws IOException {
        try {
            JSONArray array=response.getJSONArray("Items");
            if(array.length()>JellyfinProtocol.PAGE||response.optInt("StartIndex",start)!=start)throw new IOException("invalid page");
            int next=JellyfinProtocol.nextPage(start,array.length(),response.getInt("TotalRecordCount"));
            ArrayList<Item> items=new ArrayList<>(array.length());Set<String> ids=new HashSet<>();
            for(int i=0;i<array.length();i++){
                JSONObject row=array.getJSONObject(i);
                String id=JellyfinProtocol.id(row.getString("Id")),name=row.getString("Name").trim();
                if(!type.equals(row.getString("Type"))||name.isEmpty()||name.length()>1024||!ids.add(id))throw new IOException("invalid item");
                int season=type.equals("Episode")?row.optInt("ParentIndexNumber",-1):-1;
                int number=type.equals("Episode")?row.optInt("IndexNumber",-1):-1;
                if(season<-1||number<-1)throw new IOException("invalid episode");
                items.add(new Item(id,name,type,season,number));
            }
            return new Page(items,next);
        }catch(JSONException e){throw new IOException("invalid catalogue response");}
    }
    private static JSONObject request(URI uri,String method,String authorization,JSONObject body)throws IOException {
        HttpURLConnection conn=(HttpURLConnection)uri.toURL().openConnection();
        try {
            if(Thread.currentThread().isInterrupted())throw new IOException("cancelled");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(8000);conn.setReadTimeout(8000);conn.setUseCaches(false);
            conn.setRequestMethod(method);
            conn.setRequestProperty("Accept","application/json");
            conn.setRequestProperty("Authorization",authorization);
            long deadline=SourcePolicy.deadline();
            if(body!=null){
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
                if(bytes.length>4096)throw new IOException("request too large");
                conn.setDoOutput(true);conn.setFixedLengthStreamingMode(bytes.length);
                conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
                try(OutputStream out=conn.getOutputStream()){out.write(bytes);}
            }else if("POST".equals(method)){
                conn.setDoOutput(true);conn.setFixedLengthStreamingMode(0);
                try(OutputStream out=conn.getOutputStream()){}
            }
            int code=conn.getResponseCode();
            if(code==204)return new JSONObject();
            if(code!=200)throw new HttpError(code);
            if(conn.getContentLengthLong()>SourcePolicy.LIMIT)throw new IOException("response too large");
            byte[] raw=SourcePolicy.read(conn.getInputStream(),deadline);
            if(raw.length==0)return new JSONObject();
            String text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
            try{return new JSONObject(text);}catch(JSONException e){throw new IOException("invalid JSON response");}
        }finally{conn.disconnect();}
    }
}
