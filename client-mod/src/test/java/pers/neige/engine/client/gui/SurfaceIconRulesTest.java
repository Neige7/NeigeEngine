package pers.neige.engine.client.gui;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceIconRulesTest {
    private SurfaceIconRules.Rule rule(SurfaceIconRules.Mode mode,String text,boolean plain){
        return new SurfaceIconRules.Rule("minecraft:diamond",mode,text,"",plain,"demo:textures/icon.png",1,0,0);
    }
    @Test void preservesOrderAndDoesNotReadLoreOnANameMatch(){
        var exact=rule(SurfaceIconRules.Mode.EQUALS,"果子",true);
        var word=rule(SurfaceIconRules.Mode.NAME_OR_LORE,"果",true);
        var rs=new SurfaceIconRules(List.of(exact,word));
        assertSame(exact,rs.resolve("minecraft:diamond","果子","§a果子",()->fail(),()->fail()));
        assertNull(rs.resolve("minecraft:coal","果子","",()->fail(),()->fail()));
        assertSame(word,rs.resolve("minecraft:diamond","", "",()->List.of("甜果"),()->fail()));
    }
    @Test void separatesColoredNamesAndExplicitSuffixExclusions(){
        var suffix=new SurfaceIconRules.Rule("minecraft:diamond",SurfaceIconRules.Mode.SUFFIX,"币","银币",true,"demo:textures/money.png",.8,-1,1);
        var color=rule(SurfaceIconRules.Mode.CONTAINS,"§b",false);
        var rs=new SurfaceIconRules(List.of(suffix,color));
        assertSame(suffix,rs.resolve("minecraft:diamond","金币","§b金币",List::of,List::of));
        assertSame(color,rs.resolve("minecraft:diamond","银币","§b银币",List::of,List::of));
        assertNull(rs.resolve("minecraft:diamond","银币","§f银币",List::of,List::of));
    }
    @Test void rejectBadGeometryOrPaths(){
        assertThrows(IllegalArgumentException.class,()->new SurfaceIconRules.Rule("x:y",SurfaceIconRules.Mode.SUFFIX,"a","",true,"x:y",Double.NaN,0,0));
        assertThrows(IllegalArgumentException.class,()->new SurfaceIconRules.Rule("x:y",SurfaceIconRules.Mode.SUFFIX,"a","",true,"x:../a",1,0,0));
    }
}
