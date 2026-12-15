package org.kinolite.probe;
public final class CatalogRetryTest {
    private static int n;
    private static void check(boolean ok){if(!ok)throw new AssertionError("check "+n);n++;}
    public static void main(String[] args){
        long now=1800000000000L;
        check(!CatalogRetry.due(now-1000,now,false,-1,1000));
        check(CatalogRetry.due(now-CatalogCache.FRESH_MS,now,false,-1,1000));
        check(CatalogRetry.due(0,now,false,-1,1000));
        check(CatalogRetry.due(now+1,now,false,-1,1000));
        check(!CatalogRetry.due(0,now,true,1000,1000+CatalogRetry.RETRY_MS-1));
        check(CatalogRetry.due(0,now,true,1000,1000+CatalogRetry.RETRY_MS));
        check(CatalogRetry.due(now-1000,now,true,1000,1000+CatalogRetry.RETRY_MS));
        check(CatalogRetry.due(0,now,true,-1,0));
        check(CatalogRetry.due(0,now,true,1000,999));
        check(!CatalogRetry.due(now-1000,now,true,1000,1001));
        System.out.println("CatalogRetryTest "+n+"/"+n+" PASS");
    }
}
