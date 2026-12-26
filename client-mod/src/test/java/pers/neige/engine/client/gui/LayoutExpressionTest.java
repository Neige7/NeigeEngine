package pers.neige.engine.client.gui;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LayoutExpressionTest {
    private static LayoutExpression expr(String... ir){return LayoutExpression.compile(List.of(ir));}
    @Test void sharedAnchorsAndRelativeEdges(){
        var vars=Map.of("w","960","h","505","tw1","493","index","9");
        assertEquals(233.5,expr("$w","$tw1","-","#2","/").value(vars::get));
        assertEquals(271,expr("#1","#30","$index","*","+").value(vars::get));
        assertEquals(1.5,expr("#2","#1.5","min").value(vars::get));
    }
    @Test void textConditionsAndHiddenData(){
        var data=Map.of("selected","false","world","local_town","job","旅人","phase","2");
        assertEquals(0,expr("$selected","'true","str","$unbound","#0","if").value(data::get));
        assertFalse(expr("$selected","$missing","&&").enabled(data::get));
        assertTrue(expr("$world","'town","exist","$job","'旅人","str","&&").enabled(data::get));
        assertTrue(expr("$phase","#1",">","$phase","#4","<","&&").enabled(data::get));
    }
    @Test void failClosedOnUnknownInput(){
        assertThrows(IllegalArgumentException.class,()->expr("run"));
        assertThrows(IllegalArgumentException.class,()->expr("#2","min"));
        assertThrows(IllegalArgumentException.class,()->expr("#NaN"));
        assertThrows(IllegalArgumentException.class,()->expr("$money").value(k->null));
        assertThrows(IllegalArgumentException.class,()->expr("#1","#0","/").value(k->null));
        assertThrows(IllegalArgumentException.class,()->expr("$id").value(k->"1 + 2"));
        assertThrows(IllegalArgumentException.class,()->LayoutExpression.compile(Collections.nCopies(257,"#1")));
    }
    @Test void rowsAndColumns(){
        var f=new FlowLayout(false,false,600,300,15,15,2,0);
        for(int n=0;n<18;n++)assertEquals(new FlowLayout.Offset(2+85*(n%7),143*(n/7)),f.add(68,128));
        var g=new FlowLayout(true,false,40,25,3,1,2,1);
        assertEquals(new FlowLayout.Offset(2,1),g.add(8,11));
        assertEquals(new FlowLayout.Offset(2,14),g.add(7,11));
        assertEquals(new FlowLayout.Offset(15,1),g.add(5,2));
        var h=new FlowLayout(false,true,1,1,1,1,0,0);
        h.add(20,3);
        assertEquals(new FlowLayout.Offset(21,0),h.add(3,2));
    }
}
