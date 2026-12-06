package app.sanctuary.api.content.shared;

import app.sanctuary.api.content.dto.RosaryNarration;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Align in recording order, never by a simple search for the next identical Hail Mary. */
public final class RosaryAlignment {
    private RosaryAlignment() {}
    public record Word(String text, long ms, double confidence) {}
    public record Suggestion(String text, String heading, String bead, Long startMs, boolean review) {}
    private static final Pattern TOKEN=Pattern.compile("[\\p{L}\\p{N}]+");
    private static List<String> tokens(String s) {
        var t=TOKEN.matcher(Normalizer.normalize(s.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+",""));
        var a=new ArrayList<String>(); while(t.find()) a.add(t.group()); return a;
    }
    public static List<Suggestion> align(String body,String lang,List<Word> words) {
        var units=RosaryNarration.units(body,lang,true);
        var expected=new ArrayList<String>(); var offsets=new ArrayList<Integer>();
        for(var u:units) { offsets.add(expected.size()); expected.addAll(tokens(u.text())); }
        offsets.add(expected.size());
        var heard=new ArrayList<Word>();
        for(var w:words) for(var token:tokens(w.text())) heard.add(new Word(token,w.ms(),w.confidence()));
        int n=expected.size(),m=heard.size(),stride=m+1;
        if((long)(n+1)*(m+1)>32_000_000L || n>15000 || m>15000) throw new IllegalArgumentException("Recording or transcript is too long to align.");
        short[] d=new short[(n+1)*stride];
        for(int i=n-1;i>=0;i--) for(int j=m-1;j>=0;j--) {
            int k=i*stride+j;
            d[k]=expected.get(i).equals(heard.get(j).text())?(short)(1+d[k+stride+1]):(short)Math.max(d[k+stride],d[k+1]);
        }
        var early=path(d,stride,expected,heard,false); var late=path(d,stride,expected,heard,true);
        var out=new ArrayList<Suggestion>();
        for(int i=0;i<units.size();i++) {
            int a=offsets.get(i),b=offsets.get(i+1),count=0; boolean unsure=b==a||early[a]<0;
            Long ms=null;
            for(int j=a;j<b;j++) {
                int index=early[j];
                if(late[j]!=index) unsure=true;
                if(index<0) continue;
                var w=heard.get(index); if(ms==null) ms=w.ms();
                if(j==a && w.confidence()<0.78) unsure=true;
                count++;
            }
            var u=units.get(i);
            out.add(new Suggestion(u.text(),u.heading(),u.bead(),ms,unsure || count<0.85*(b-a)));
        }
        return out;
    }
    private static int[] path(short[] d,int stride,List<String> e,List<Word> h,boolean other) {
        int[] match=new int[e.size()]; Arrays.fill(match,-1);
        int i=0,j=0;
        while(i<e.size() && j<h.size()) {
            int k=i*stride+j; if(d[k]==0)break;
            if(other && d[k]==d[k+1]) j++;
            else if(!other && d[k]==d[k+stride]) i++;
            else if(e.get(i).equals(h.get(j).text())) { match[i++]=j++; }
            else if(d[k]==d[k+stride]) i++; else j++;
        }
        return match;
    }
}
