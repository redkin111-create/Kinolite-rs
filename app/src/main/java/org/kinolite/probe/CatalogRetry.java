package org.kinolite.probe;

/** Refresh policy: monotonic retry delay for failed sources; wall clock for cache age. */
final class CatalogRetry {
    static final long RETRY_MS=120000L;
    private CatalogRetry(){}
    static boolean due(long saved,long now,boolean failed,long lastAttempt,long elapsed){
        if(failed)return lastAttempt<0||elapsed<lastAttempt||elapsed-lastAttempt>=RETRY_MS;
        return !CatalogCache.usable(saved,now)||now-saved>=CatalogCache.FRESH_MS;
    }
}
