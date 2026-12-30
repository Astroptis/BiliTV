package com.astroptis.bilitv.api;

public final class StreamSource {
    public enum Kind { DASH, PROGRESSIVE }
    public Kind kind;
    public String videoUrl;
    public String audioUrl;
    public String url;
    public String backupUrl;
    public int qn;
    /** 该片源可提供的最高清晰度（用于判断「受限」还是「片源本身只有低清」）。 */
    public int maxQn;
    public String referer;
}
